package com.fossilsaddon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

public enum SnakeColor {
    NORMAL("", 0),
    ALBINO("albino", 0.05f),
    MELANISTIC("melanistic", 0.02f);

    private static final SnakeColor[] ALL = values();

    /** Start of the texture name, for example "albino_". */
    public final String prefix;
    final float chance;
    private final String tag;

    SnakeColor(String name, float chance) {
        this.prefix = name.isEmpty() ? "" : name + "_";
        this.chance = chance;
        this.tag = name.isEmpty() ? "" : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static SnakeColor byIndex(int index) {
        return ALL[index >= 0 && index < ALL.length ? index : 0];
    }

    static SnakeColor roll(RandomSource random, float albino, float melanistic) {
        float value = random.nextFloat();
        return value < albino ? ALBINO : value < albino + melanistic ? MELANISTIC : NORMAL;
    }

    /** Stored as "Albino" and "Melanistic", so snakes saved before the melanistic one existed still load. */
    public void save(CompoundTag to) {
        for (SnakeColor color : ALL) if (color != NORMAL) to.putBoolean(color.tag, color == this);
    }

    static SnakeColor load(CompoundTag from) {
        for (SnakeColor color : ALL) if (color != NORMAL && from.getBoolean(color.tag)) return color;
        return NORMAL;
    }
}
