package com.kadamitas.warlockery.magic;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** The four cardinal camera strokes, in drawing order. Repeated strokes count. */
public final class BranchGestures {
    public record Sign(SymbolSpell spell, int rank) {
        public Sign {
            if (rank < 1 || rank > 3) throw new IllegalArgumentException("Unknown sign rank " + rank);
        }

        public int cost() {
            final int base = switch (spell) {
                case DEATH_KNELL -> 101;
                case CALM_SKIES -> 100;
                case SNUFF_LIGHT -> 50;
                case ABYSSAL_BANISHMENT -> 25;
                case DREAD_SIGIL -> 20;
                case DOMINATE -> 10;
                case AGONY, STUN, URN_FIRST, URN_SECOND, URN_THIRD, URN_FOURTH -> 5;
                case DELVE -> 3;
                case SOULFIRE_LANCE -> 2;
                default -> 1;
            };
            return base << (rank - 1);
        }
    }

    private static final Map<String, Sign> PATTERNS = build();
    private static final Set<String> PREFIXES = PATTERNS.keySet().stream()
        .flatMap(word -> IntStream.range(1, word.length()).mapToObj(i -> word.substring(0, i)))
        .collect(Collectors.toUnmodifiableSet());

    private BranchGestures() {}

    public static Map<String, Sign> patterns() {
        return PATTERNS;
    }

    static boolean unfinished(final String strokes) {
        return PREFIXES.contains(strokes);
    }

    private static Map<String, Sign> build() {
        final Map<String, Sign> signs = new LinkedHashMap<>();
        add(signs, SymbolSpell.GRASP_OF_AIR, 1, "LURRD", "LURRRD");
        add(signs, SymbolSpell.GRASP_OF_AIR, 2, "LUURRDD", "LUURRRDD");
        add(signs, SymbolSpell.GRASP_OF_AIR, 3, "LUUURRRDDD", "LUUURRRRDDD");
        add(signs, SymbolSpell.WELLSPRING, 1, "UURRD", "UURRRD");
        add(signs, SymbolSpell.WELLSPRING, 2, "UUURRDD", "UUURRRDD");
        add(signs, SymbolSpell.WELLSPRING, 3, "UUUURRDDD", "UUUURRRDDD");
        add(signs, SymbolSpell.UNSEAL, 1, "RURRD", "RURRRD", "RUURRDD", "RUURRRDD");
        add(signs, SymbolSpell.DEATH_KNELL, 1, "DDRRUULLLLDDR");
        add(signs, SymbolSpell.REINFORCE, 1, "ULUUR", "ULUUUR", "ULLUURR");
        add(signs, SymbolSpell.REINFORCE, 2, "ULLUUURR");
        add(signs, SymbolSpell.REINFORCE, 3, "ULLLUUUURRR");
        add(signs, SymbolSpell.SEAL, 1, "LLDDR", "LLDDDR", "LLLDDRR", "LLLDDRDR");
        add(signs, SymbolSpell.BEWILDER, 1, "LLUUR", "LLLUURR");
        add(signs, SymbolSpell.BEWILDER, 2, "LLLUUURR");
        add(signs, SymbolSpell.BEWILDER, 3, "LLLLUUUURRR");
        add(signs, SymbolSpell.AGONY, 1, "DLDDR", "DLLDDRR");
        add(signs, SymbolSpell.AGONY, 2, "DLDDDR", "DLLDDDRR");
        add(signs, SymbolSpell.AGONY, 3, "DLLLDDDDRRR");
        add(signs, SymbolSpell.DELVE, 1, "UULD", "UUULDD", "UULLDR");
        add(signs, SymbolSpell.DELVE, 2, "UUULLDDR", "UUUULLDDDR", "UUULLLDDRR");
        add(signs, SymbolSpell.DELVE, 3, "UUUULLLDDDRR");
        add(signs, SymbolSpell.AWAKEN, 1, "ULURLUR");
        add(signs, SymbolSpell.AWAKEN, 2, "ULLURRLLURR");
        add(signs, SymbolSpell.AWAKEN, 3, "ULLLURRRLLLURRR");
        add(signs, SymbolSpell.MEND_FLESH, 1, "RULDDR");
        add(signs, SymbolSpell.MEND_FLESH, 2, "RUULDDDDR", "RRULLDDRR");
        add(signs, SymbolSpell.MEND_FLESH, 3, "RRUULLDDDDRR");
        add(signs, SymbolSpell.DISARM, 1, "UUD", "UUUDD");
        add(signs, SymbolSpell.DISARM, 2, "UUUUDDD");
        add(signs, SymbolSpell.DISARM, 3, "UUUUUDDDD");
        add(signs, SymbolSpell.INFERNAL_GLYPH, 1, "RURLUR");
        add(signs, SymbolSpell.REPULSE, 1, "RRL", "RRRLL");
        add(signs, SymbolSpell.REPULSE, 2, "RRRRLLL");
        add(signs, SymbolSpell.REPULSE, 3, "RRRRRLLLL");
        add(signs, SymbolSpell.HOBBLE, 1, "LLR", "LLLRR");
        add(signs, SymbolSpell.HOBBLE, 2, "LLLLRRR");
        add(signs, SymbolSpell.HOBBLE, 3, "LLLLLRRRR");
        add(signs, SymbolSpell.DOMINATE, 1, "RDDDD");
        add(signs, SymbolSpell.KINDLE, 1, "LUUDD");
        add(signs, SymbolSpell.KINDLE, 2, "LUUUDDD");
        add(signs, SymbolSpell.KINDLE, 3, "LUUUUDDDD");
        add(signs, SymbolSpell.WARLOCKLIGHT, 1, "DDDR");
        add(signs, SymbolSpell.CALM_SKIES, 1, "UUURRDURRDD");
        add(signs, SymbolSpell.SNUFF_LIGHT, 1, "UURDRU");
        add(signs, SymbolSpell.SENTINEL_WARD, 1, "DDU", "DDDUU", "DDDDUUU");
        add(signs, SymbolSpell.STUN, 1, "RRULUR", "RRRULLURR");
        add(signs, SymbolSpell.STUN, 2, "RRUULUUR", "RRRUULLUURR");
        add(signs, SymbolSpell.SOULFIRE_LANCE, 1, "LLUDD", "LLUUDDDD", "LLLUDD", "LLLUUDDDD", "LLLLUDD", "LLLLUUDDDD");
        add(signs, SymbolSpell.RAVENOUS_COMMUNION, 1, "RRUDD", "RRUUDDDD", "RRRUDD", "RRRUUDDDD", "RRRRUDD", "RRRRUUDDDD");
        add(signs, SymbolSpell.DREAD_SIGIL, 1, "UULRR", "UULLRRRR", "UUULRR", "UUULLRRRR", "UUUULRR", "UUUULLRRRR");
        add(signs, SymbolSpell.ABYSSAL_BANISHMENT, 1, "DDLRR", "DDLLRRRR", "DDDLRR", "DDDLLRRRR", "DDDDLRR", "DDDDLLRRRR");
        add(signs, SymbolSpell.URN_FIRST, 1, "RULLD");
        add(signs, SymbolSpell.URN_SECOND, 1, "LDRRU");
        add(signs, SymbolSpell.URN_THIRD, 1, "DRUUL");
        add(signs, SymbolSpell.URN_FOURTH, 1, "ULDDR");
        add(signs, SymbolSpell.BECKON, 1, "UUURRDL");
        return Collections.unmodifiableMap(signs);
    }

    private static void add(final Map<String, Sign> signs, final SymbolSpell spell, final int rank, final String... words) {
        final Sign sign = new Sign(spell, rank);
        for (String word : words) {
            if (signs.putIfAbsent(word, sign) != null) {
                throw new IllegalStateException("Duplicate branch gesture " + word);
            }
        }
    }
}
