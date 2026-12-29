"""Machine acquisition, companion recipes and private first-use hints."""
import json
from pathlib import Path


# Machine recipes use their own server-synced catalog. Only crafting and furnace IDs
# belong in vanilla recipe rewards. Both active block variants share one discovery.
GUIDES = {
    'alchemical_oven': (['alchemical_oven','alchemical_oven_lit'],
                        ['ingredient_clay_jar_soft','ingredient_clay_jar_from_smelting','fume_funnel','ingredient_book_oven']),
    'distillery': (['distilleryidle','distilleryburning'], ['altar','ingredient_clay_jar_soft','ingredient_book_distilling']),
    'kettle': (['kettle'], ['cauldronbook','brewbag']),
    'cauldron': (['cauldron','ingredient_annointing_paste'], ['cauldronbook','ingredient_book_herbology']),
    'spinningwheel': (['spinningwheel'], ['altar','ingredient_book_distilling']),
    'silvervat': (['silvervat'], ['ingredient_book_distilling','wolftrap']),
    'brazier': (['brazier'], ['altar','ingredient_book_burning']),
}

# Custom crafting preserves a binding or urn contents. A plain recipe-book
# result cannot express that, so teach the action and its prerequisite instead.
SPECIAL = {
    'bind_compass': (['playercompass'], ['sympathetic_vial']),
    'sign_contract': (['ingredient_contract','ingredient_contract_blaze','ingredient_contract_evaporate',
                       'ingredient_contract_fiery_touch','ingredient_contract_resist_fire','ingredient_contract_smelting'],
                      ['sympathetic_vial','ingredient_book_burning']),
    'archfiends_urn_upgrade': (['archfiends_urn'], ['ingredient_book_burning']),
}


def supplement(unlock, recipe):
    """Add alternatives for missing ingredients, preserving existing progress and early book unlocks."""
    criteria = unlock['criteria']
    group, = unlock['requirements']
    if set(group) != criteria.keys():
        raise ValueError('Unexpected recipe advancement requirements')
    ingredients = set(recipe.get('key', {}).values()) | set(recipe.get('ingredients', []))
    if 'ingredient' in recipe:
        ingredients.add(recipe['ingredient'])
    if not ingredients:
        raise ValueError('No recipe inputs for '+str(unlock['rewards']))
    for criterion in criteria.values():
        if criterion['trigger'] == 'minecraft:inventory_changed':
            predicate, = criterion['conditions']['items']
            ingredients.discard(predicate['items'])
    for item in sorted(ingredients):
        # Criterion names stay stable if a different ingredient is later added to the recipe.
        name = 'has_tag_' + item[1:] if item.startswith('#') else 'has_item_' + item
        key = name.replace(':','_').replace('/','_')
        if key in criteria:
            raise ValueError('Ambiguous criterion '+key)
        criteria[key] = {'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':item}]}}
        group.append(key)
    return len(ingredients)


def survival_recipes(emit):
    """Close the missing input path for both the oven and furnace stew recipes."""
    proteins = ['minecraft:'+name for name in 'beef porkchop chicken mutton rabbit cod salmon'.split()]
    proteins.append('warlockery:ingredient_odd_porkchop_raw')
    emit('data/warlockery/tags/item/stew_proteins.json', {'replace':False,'values':proteins})
    recipe = {
        'type':'minecraft:crafting_shapeless', 'category':'misc',
        'ingredients':['minecraft:bowl','minecraft:carrot','minecraft:potato','minecraft:brown_mushroom',
                       'warlockery:garlic','#warlockery:stew_proteins'],
        'result':{'id':'warlockery:stewraw'},
    }
    target = 'warlockery:stewraw'
    unlock = {
        'parent':'minecraft:recipes/root',
        'criteria':{'has_the_recipe':{'trigger':'minecraft:recipe_unlocked','conditions':{'recipes':target}}},
        'requirements':[['has_the_recipe']], 'rewards':{'recipes':[target]},
    }
    supplement(unlock,recipe)
    emit('data/warlockery/recipe/stewraw.json',recipe)
    emit('data/warlockery/advancement/recipes/misc/stewraw.json',unlock)


def supplement_pack(archive, emit):
    survival_recipes(emit)
    prefix = 'data/warlockery/advancement/recipes/'
    for path in archive.namelist():
        if not path.startswith(prefix) or not path.endswith('.json'):
            continue
        unlock = json.loads(archive.read(path))
        target, = unlock['rewards']['recipes']
        recipe = json.loads(archive.read('data/warlockery/recipe/'+target.removeprefix('warlockery:')+'.json'))
        if supplement(unlock, recipe):
            emit(path, unlock)


def messages(locale):
    lines = json.loads(Path(__file__).with_name('machine-discovery.json').read_bytes())[locale]
    groups = json.loads(Path(__file__).with_name('item-groups.json').read_bytes())[locale]
    if lines.keys() != set(GUIDES) | set(SPECIAL) | {'intro','book','optional_jar','fuel','stew_proteins'} or not all(lines.values()):
        raise ValueError('Missing machine discovery text for '+locale)
    proteins = lines.pop('stew_proteins')
    return {'manual.warlockery.ingredient.stew_proteins':proteins, 'tag.item.warlockery.stew_proteins':proteins,
            **{'tag.item.warlockery.'+path:label for path,label in groups.items()},
            **{'discovery.warlockery.'+k:v for k,v in lines.items()}}


def check_item_groups(paths, language, locale):
    """Validate the actual pack including added recipes and tags in nested folders."""
    prefix = 'data/warlockery/tags/item/'
    for path in paths:
        if not path.startswith(prefix) or not path.endswith('.json'):
            continue
        key = 'tag.item.warlockery.' + path[len(prefix):-5].replace('/', '.')
        label = language.get(key)
        if not isinstance(label, str) or not label.strip() or label.strip() == key:
            raise ValueError(f'Missing {locale} translation for {path} ({key})')


def generate(version, available, emit):
    old = version == '1.12.2'
    modern = version == '26.4.1'
    singular = modern or version == '1.21.1'
    base = 'assets/warlockery/' if old else 'data/warlockery/'
    adv = base + ('advancement/' if singular else 'advancements/') + 'discovery/'
    functions = base + ('function/' if singular else 'functions/') + 'discovery/'

    def advancement(items, icon, title, description):
        criteria = {}
        for name in items:
            value = 'warlockery:'+name
            predicate = ({'items':value} if singular else {'items':[value]} if version == '1.20.1'
                         else {'item':value})
            criteria['has_'+name] = {'trigger':'minecraft:inventory_changed','conditions':{'items':[predicate]}}
        return {
            'criteria':criteria, 'requirements':[list(criteria)],
            'display':{
                'icon':{'id' if singular else 'item':icon},
                'title':title, 'description':{'translate':'discovery.warlockery.'+description},
                'show_toast':False, 'announce_to_chat':False, 'hidden':False, 'frame':'task',
            },
        }

    entries = {**GUIDES, **SPECIAL}
    root = advancement([i for items,_ in entries.values() for i in items], 'minecraft:book',
                       {'text':'Warlockery'}, 'intro')
    root['display']['background'] = ('minecraft:gui/advancements/backgrounds/stone' if modern else
                                     'minecraft:textures/gui/advancements/backgrounds/stone.png')
    emit(adv+'start.json',root)
    for key,(items,recipes) in entries.items():
        title = ('item.' if key in SPECIAL else 'block.')+'warlockery.'+items[0]
        if old and key in SPECIAL:
            title += '.name'
        record = advancement(items,'warlockery:'+items[0],{'translate':title},key)
        record['parent'] = 'warlockery:discovery/start'
        recipes = [r for r in recipes if not (old and r.endswith('_from_smelting'))]
        if not set(recipes) <= available:
            raise ValueError('Unknown discovery recipe for '+key)
        record['rewards'] = {'recipes':['warlockery:'+r for r in recipes]}
        if old:
            # 1.12 mods do not ship data pack functions. The native advancement event handles the hint.
            record['display']['show_toast'] = True
        else:
            record['rewards']['function'] = 'warlockery:discovery/'+key
            parts = [{'translate':title,'color':'gold'},{'text':'  '},
                     {'translate':'discovery.warlockery.'+key,'color':'white'}]
            if key in GUIDES:
                parts += [{'text':'  '},{'translate':'discovery.warlockery.book','color':'aqua'}]
            emit(functions+key+'.mcfunction','tellraw @s '+json.dumps(parts,separators=(',',':'))+'\n')
        emit(adv+key+'.json',record)
