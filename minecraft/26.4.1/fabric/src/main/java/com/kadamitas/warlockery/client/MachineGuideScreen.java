package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.compat.viewer.MachineRecipeDiagram;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerCatalog;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerIngredients;
import com.kadamitas.warlockery.crafting.BrazierEffectRuntime;
import com.kadamitas.warlockery.crafting.MachineProfile;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.crafting.MachineRecipeSlotPlan;
import com.kadamitas.warlockery.crafting.PowerMode;
import com.kadamitas.warlockery.util.ItemIngredient;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A read-only machine recipe book. It uses the same server catalog and tag resolution as recipe viewers. */
final class MachineGuideScreen extends Screen {
    private static final int HEIGHT = 226;
    private static final int INK = 0xFFF7F1FF;
    private static final int MUTED = 0xFFCEC1DA;
    private static final int WATER = 0xFF9ADEFF;
    private final MachineScreen parent;
    private final MachineProfile profile;
    private final int accent;
    private List<MachineRecipeManager.Match> source;
    private List<Page> pages = List.of(), matches = List.of();
    private int left, top, panelWidth, index, ticks;
    private String query = "";
    private Button previous, next;

    private record Icon(int x, int y, List<ItemStack> choices, Component hint, boolean output) {}
    private record Page(Component name, String ingredients, String results, List<Icon> icons,
                        Component cost, Component note, int rank) {}

    MachineGuideScreen(final MachineScreen parent, final int accent) {
        super(parent.getTitle());
        this.parent = parent;
        this.profile = MachineProfiles.forRecipeType(parent.getMenu().kind()).orElseThrow();
        this.accent = accent;
    }

    @Override protected void init() {
        panelWidth = Math.min(386, width - 16);
        left = (width-panelWidth)/2;
        top = (height-HEIGHT)/2;
        final Component label = Component.translatable("screen.warlockery.manual.search");
        final EditBox box = addRenderableWidget(new EditBox(font,left+11,top+26,panelWidth-22,19,label));
        box.setHint(label);
        box.setMaxLength(64);
        box.setValue(query);
        box.setResponder(value -> {
            query = value;
            index = 0;
            filter();
        });
        int size = (panelWidth-30)/3, y = top+HEIGHT-29;
        previous = addRenderableWidget(Button.builder(Component.translatable("screen.warlockery.manual.previous"),
            _ -> move(-1)).bounds(left+10,y,size,20).build());
        next = addRenderableWidget(Button.builder(Component.translatable("screen.warlockery.manual.next"),
            _ -> move(1)).bounds(left+panelWidth-size-10,y,size,20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.warlockery.manual.back"),
            _ -> onClose()).bounds(left+(panelWidth-size)/2,y,size,20).build());
        refresh();
        filter();
    }

    private void refresh() {
        final var catalog = RecipeViewerCatalog.machines();
        if (source == catalog) return;
        source = catalog;
        pages = catalog.stream().filter(match -> profile.recipeType().equals(match.recipe().machine()))
            .map(this::page).sorted(Comparator.comparingInt(Page::rank).reversed()).toList();
        filter();
    }

    private Page page(final MachineRecipeManager.Match match) {
        final var recipe = match.recipe();
        final var icons = new ArrayList<Icon>();
        final var text = new StringBuilder();
        final var inputs = MachineRecipeSlotPlan.inputSlots(profile, recipe);
        int rank = switch (match.id().getPath()) {
            case "oven_logs", "distill_vitriol", "spin_wool", "brazier_summon_spectre" -> 2;
            case "oven_saplings" -> 1;
            default -> 0;
        };
        for (int i=0; i<inputs.size(); i++) {
            final var pos = MachineRecipeDiagram.slot(profile,inputs.get(i));
            final var choices = RecipeViewerIngredients.machineInputs(match,i);
            // Show the group's name even when its examples cycle. Leave unnamed pack tags alone.
            final Component group = ItemIngredient.parse(recipe.inputs().get(i).ingredient())
                .filter(ItemIngredient::tag).map(item -> Util.makeDescriptionId("tag.item", item.id()))
                .filter(Language.getInstance()::has).map(Component::translatable).orElse(null);
            if (group != null) text.append(' ').append(group.getString());
            icons.add(new Icon(pos.x(),pos.y(),choices,group,false));
            for (ItemStack example : choices) describe(text, example);
            // A recipe using materials already in this machine appears before generic examples.
            for (int slot=0; slot<profile.inputSlots(); slot++) {
                final var stack = parent.getMenu().getSlot(slot).getItem();
                if (!stack.isEmpty() && choices.stream().anyMatch(s -> stack.is(s.getItem()))) {
                    rank += 10;
                    break;
                }
            }
        }
        if (recipe.requiresFuel() && profile.hasFuelSlot()) {
            final var pos = MachineRecipeDiagram.slot(profile,profile.fuelSlot());
            describe(text, new ItemStack(Items.COAL));
            icons.add(new Icon(pos.x(),pos.y(),List.of(new ItemStack(Items.COAL)),
                Component.translatable("discovery.warlockery.fuel"),false));
        }
        boolean fumes = "alchemical_oven".equals(profile.recipeType()) && recipe.outputs().size()>1;
        if (fumes && !inputs.contains(profile.dedicatedInputSlot())) {
            final var pos = MachineRecipeDiagram.slot(profile,profile.dedicatedInputSlot());
            RecipeViewerIngredients.directItem("warlockery:ingredient_clay_jar",1).ifPresent(jar -> {
                describe(text, jar);
                icons.add(new Icon(pos.x(),pos.y(),List.of(jar),
                    Component.translatable("discovery.warlockery.optional_jar"),false));
            });
        }
        recipe.fluid().ifPresent(fluid -> {
            final var examples = RecipeViewerIngredients.fluids(fluid.ingredient()).stream()
                .flatMap(f -> BuiltInRegistries.ITEM.get(f.getBucket()).stream())
                .map(ItemStack::new).filter(s -> !s.isEmpty()).toList();
            examples.forEach(example -> describe(text, example));
            icons.add(new Icon(MachineRecipeDiagram.FLUID_X,MachineRecipeDiagram.ARROW_Y,examples,
                Component.literal(fluid.amount()+" mB"),false));
        });
        Component heading = title;
        final var results = new StringBuilder();
        for (int i=0; i<recipe.outputs().size(); i++) {
            final var output = recipe.outputs().get(i);
            final var pos = MachineRecipeDiagram.slot(profile,profile.outputStart()+i);
            final var stack = RecipeViewerIngredients.directItem(output.item(),output.count());
            if (stack.isPresent()) {
                if (i==0) heading = stack.get().getHoverName();
                describe(results, stack.get());
            }
            icons.add(new Icon(pos.x(),pos.y(),stack.stream().toList(),i==1 && fumes
                ? Component.translatable("manual.warlockery.machine_recipe.oven_fumes") : null,true));
        }
        final var effect = BrazierEffectRuntime.Effect.fromRecipe(match.id());
        if (effect.isPresent()) heading = Component.translatable("jei.warlockery.effect."+effect.get().recipePath());
        final var cost = Component.translatable("jei.warlockery.machine.processing_time",Math.max(1,recipe.processingTime()/20));
        if (recipe.requiresFuel()) cost.append("   ").append(Component.translatable("jei.warlockery.machine.fuel"));
        if (profile.requiresExternalHeat()) cost.append("   ").append(Component.translatable("jei.warlockery.machine.heat"));
        recipe.fluid().ifPresent(f -> cost.append("   ").append(Component.literal(f.amount()+" mB").withColor(WATER)));
        if (recipe.altarPower()>0) cost.append("   ").append(Component.translatable("jei.warlockery.machine.altar_power",
            recipe.altarPower()));
        final Component note;
        if (profile.recipeType().equals("alchemical_oven") && !fumes)
            note = Component.translatable("manual.warlockery.machine_recipe.requires_fuel").append("  ")
                .append(Component.translatable("manual.warlockery.machine_recipe.produces",
                    recipe.outputs().getFirst().count(),heading));
        else if (profile.recipeType().equals("brazier")) note = Component.translatable("manual.warlockery.machine_recipe.ignite");
        else if (recipe.powerMode()==PowerMode.CONTINUOUS) note = Component.translatable("manual.warlockery.machine_recipe.continuous_power");
        else if (profile.recipeType().equals("cauldron") || profile.recipeType().equals("kettle"))
            note = Component.translatable("manual.warlockery.machine_recipe.heat");
        else note = Component.translatable("discovery.warlockery."+profile.recipeType());
        text.append(' ').append(match.id().getPath());
        results.append(' ').append(heading.getString());
        return new Page(heading,normalize(text.toString()),normalize(results.toString()),List.copyOf(icons),cost,note,rank);
    }

    private static void describe(StringBuilder into, ItemStack stack) {
        into.append(' ').append(stack.getHoverName().getString()).append(' ')
            .append(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static String normalize(String text) {
        return text.replace('_',' ').strip().toLowerCase(Locale.ROOT);
    }

    private void filter() {
        final String needle = normalize(query);
        if (needle.isEmpty()) {
            matches = pages;
        } else {
            // A base can appear in hundreds of brews. Put its own recipe before its uses.
            final var found = new ArrayList<Page>();
            final var uses = new ArrayList<Page>();
            for (var page : pages) {
                if (page.results().contains(needle)) found.add(page);
                else if (page.ingredients().contains(needle)) uses.add(page);
            }
            found.addAll(uses);
            matches = found;
        }
        index = Math.min(index,Math.max(0,matches.size()-1));
        previous.active = next.active = matches.size()>1;
    }

    private void move(int step) {
        if (!matches.isEmpty()) index = Math.floorMod(index + step,matches.size());
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical==0 || matches.size()<2) return super.mouseScrolled(x,y,horizontal,vertical);
        move(vertical<0 ? 1 : -1);
        return true;
    }

    private boolean stillOpen() {
        return minecraft.player != null && minecraft.player.containerMenu == parent.getMenu();
    }

    @Override public void tick() {
        if (!stillOpen()) {
            minecraft.gui.setScreen(null);
            return;
        }
        ticks++;
        refresh();
    }

    @Override public void onClose() { minecraft.gui.setScreen(stillOpen() ? parent : null); }
    @Override public boolean isPauseScreen() { return false; }

    static void fit(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int maxWidth, int color) {
        int width = font.width(text);
        float scale = width>maxWidth ? (float) maxWidth / width : 1;
        g.pose().pushMatrix();
        g.pose().translate(x,y+Math.round((1-scale)*4));
        g.pose().scale(scale,scale);
        g.text(font,text,0,0,color,true);
        g.pose().popMatrix();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        final int right=left+panelWidth, center=left+panelWidth/2;
        g.fill(left-2,top-2,right+2,top+HEIGHT+2,0xCC080610);
        g.fill(left,top,right,top+HEIGHT,0xFF231B32);
        g.outline(left,top,panelWidth,HEIGHT,0xFF746386);
        g.fill(left+1,top+1,right-1,top+3,accent);
        fit(g,font,title.copy().append("  /  ").append(Component.translatable("screen.warlockery.machine.recipes")),
            left+11,top+11,panelWidth-100,accent);
        final String count=(matches.isEmpty()?0:index+1)+" / "+matches.size();
        g.text(font,count,right-12-font.width(count),top+11,MUTED,true);
        if (matches.isEmpty()) {
            g.centeredText(font,Component.translatable("screen.warlockery.manual.no_results"),center,top+100,INK);
        } else {
            final Page page=matches.get(index);
            final int titleWidth = Math.min(panelWidth-28,font.width(page.name()));
            fit(g,font,page.name(),center-titleWidth/2,top+52,titleWidth,INK);
            g.fill(left+11,top+65,right-11,top+129,0xFF171221);
            g.outline(left+11,top+65,panelWidth-22,64,0xFF4D425F);
            final int start = center-MachineRecipeDiagram.WIDTH/2;
            g.centeredText(font,Component.literal("→"),start+112,top+93,accent);
            for (final Icon icon : page.icons()) drawIcon(g,icon,start+icon.x(),top+66+icon.y());
            int costWidth = Math.min(panelWidth-22,font.width(page.cost()));
            fit(g,font,page.cost(),center-costWidth/2,top+135,costWidth,accent);
            final var lines = font.split(page.note(),panelWidth-28);
            int lineY = top+151;
            for (final var line : lines) {
                if (lineY+font.lineHeight>top+194) break;
                g.text(font,line,left+14,lineY,MUTED,false);
                lineY += font.lineHeight+1;
            }
            if (lineY<top+151+lines.size()*(font.lineHeight+1) && g.mouseX()>=left && g.mouseX()<right
                    && g.mouseY()>=top+149 && g.mouseY()<top+194) g.setTooltipForNextFrame(font,lines,g.mouseX(),g.mouseY());
        }
        super.extractRenderState(g);
    }

    private void drawIcon(GuiGraphicsExtractor g, Icon icon, int x, int y) {
        boolean hover = g.mouseX()>=x-1 && g.mouseX()<x+17 && g.mouseY()>=y-1 && g.mouseY()<y+17;
        g.fill(x-1,y-1,x+17,y+17,hover ? 0xFF645572 : 0xFF362D43);
        g.outline(x-1,y-1,18,18,hover ? INK : icon.output()?accent:0xFF766D86);
        if (icon.choices().isEmpty()) {
            g.centeredText(font,Component.literal("?"),x+8,y+4,MUTED);
            return;
        }
        final ItemStack stack = icon.choices().get((ticks/32)%icon.choices().size());
        g.fakeItem(stack,x,y);
        g.itemDecorations(font,stack,x,y);
        if (hover) {
            if (icon.hint()==null) g.setTooltipForNextFrame(font,stack,g.mouseX(),g.mouseY());
            else g.setTooltipForNextFrame(font,font.split(stack.getHoverName().copy().append("\n")
                .append(icon.hint().copy().withColor(accent)),205),g.mouseX(),g.mouseY());
        }
    }
}
