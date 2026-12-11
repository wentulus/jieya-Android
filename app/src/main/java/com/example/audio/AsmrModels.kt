package com.example.audio

enum class ThemeMode(
    val id: String,
    val displayName: String,
    val description: String,
    val isDark: Boolean,
    val previewColorHex: Long,
    val accentColorHex: Long
) {
    WARM_CREAM("warm_cream", "暖阳米", "奶油暖白 · 温和护眼", false, 0xFFF7F3EA, 0xFFD98A3C),
    MIST_SAGE("mist_sage", "森雾绿", "晨雾草木 · 舒缓呼吸", false, 0xFFEDF3EE, 0xFF4F7E68),
    FROST_BLUE("frost_blue", "静海蓝", "浅海冰雾 · 冷静专注", false, 0xFFEDF3F8, 0xFF4C6B94),
    TWILIGHT_SLATE("twilight_slate", "暮色炭灰", "低眩暖灰 · 夜间柔光", true, 0xFF1A1D26, 0xFF9FB0F6),
    NIGHT_BLACK("night_black", "极夜纯黑", "纯黑夜幕 · 沉静助眠", true, 0xFF000000, 0xFF80CBC4);

    companion object {
        fun fromId(id: String): ThemeMode = when (id) {
            "light" -> WARM_CREAM
            "dark" -> NIGHT_BLACK
            "system" -> WARM_CREAM
            else -> entries.find { it.id == id } ?: WARM_CREAM
        }
    }
}

enum class AsmrTriggerSound(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    WOODEN_FISH("wooden_fish", "木鱼轻叩", "温润空灵木质敲击"),
    MECH_SWITCH("mech_switch", "青轴键盘", "清脆两段机械段落音"),
    GLASS_NAIL("glass_nail", "指尖叩玻", "透亮清脆玻璃敲击"),
    BAMBOO_PICK("bamboo_pick", "采耳竹签", "细腻舒爽竹片轻拨"),
    QUARTZ_CLINK("quartz_clink", "晶石轻碰", "矿石清冷泛音碰撞"),
    WATER_DROP("water_drop", "水滴落玉", "空灵水珠坠落回响"),
    BUBBLE_SNAP("bubble_snap", "脆响泡泡", "饱满空气膜爆裂声"),
    SAND_SHAKER("sand_shaker", "沙锤细刷", "沙沙绵密颗粒摩擦"),
    GUITAR_PICK("guitar_pick", "拨片清弦", "柔和尼龙弦轻拨"),
    METAL_RATCHET("metal_ratchet", "精密棘轮", "钟表擒纵微机械声"),
    TYPEWRITER_KEY("typewriter_key", "复古打字机", "扎实机械连杆敲击"),
    CAMERA_SHUTTER("camera_shutter", "相机快门", "干脆双叶机械快门"),
    XYLOPHONE_WOOD("xylophone_wood", "清脆木琴", "暖木音条清亮弹击"),
    STEEL_RULER("steel_ruler", "钢尺弹片", "弹性金属片嗡鸣拨动"),
    CERAMIC_TAP("ceramic_tap", "陶瓷轻敲", "釉面瓷器清雅叮响"),
    ICE_CLINK("ice_clink", "冰块碰撞", "透心清冽冰晶磕碰"),
    COMB_FLICK("comb_flick", "拨动梳齿", "密集细齿弹性连拨"),
    BRASS_BELL("brass_bell", "铜铃微响", "小巧黄铜铃铛清振");

    companion object {
        fun fromId(id: String): AsmrTriggerSound =
            entries.find { it.id == id } ?: MECH_SWITCH
    }
}

enum class AmbientSoundscape(
    val id: String,
    val displayName: String,
    val description: String
) {
    NONE("none", "静谧无声", "仅保留互动触发音效"),
    SOFT_RAIN("soft_rain", "晨间细雨", "清亮雨滴轻落窗棂"),
    FOREST_STREAM("forest_stream", "林间溪流", "持续清澈汩汩流水声"),
    COZY_HEARTH("cozy_hearth", "温暖壁炉", "炭火暖烘与木柴噼啪"),
    OCEAN_WAVES("ocean_waves", "潮汐微浪", "舒缓海浪呼吸节律"),
    TEMPLE_BOWL("temple_bowl", "深山古刹", "颂钵泛音与悠远钟鸣");

    companion object {
        fun fromId(id: String): AmbientSoundscape =
            entries.find { it.id == id } ?: NONE
    }
}

enum class ParticleTimbre(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    HARP("harp", "柔美竖琴", "温暖泛音拨弦"),
    XYLOPHONE("xylophone", "清脆木琴", "通透圆润敲击"),
    MUSIC_BOX("music_box", "八音盒", "晶莹甜美金属齿音"),
    GLASS_HARMONICA("glass_harmonica", "水晶玻璃琴", "空灵纯净玻璃共鸣"),
    GUZHENG("guzheng", "古筝泛音", "东方清雅余韵弦音"),
    WIND_CHIME("wind_chime", "空灵风铃", "高频闪烁铃片泛音"),
    WARM_PAD("warm_pad", "温暖合成Pad", "绵长梦幻氛围和弦");

    companion object {
        fun fromId(id: String): ParticleTimbre =
            entries.find { it.id == id } ?: HARP
    }
}

enum class StereoMode(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    OFF(
        id = "off",
        displayName = "关闭立体声",
        shortLabel = "关闭",
        description = "左右声道完全一致，声场居中凝聚，适合桌面单扬声器外放"
    ),
    SOFT(
        id = "soft",
        displayName = "柔和空间感",
        shortLabel = "柔和",
        description = "适度拉开左右声场并保留温和耳际串音，久听放松不偏耳"
    ),
    WIDE(
        id = "wide",
        displayName = "宽广立体声",
        shortLabel = "宽广",
        description = "最大化左右分离、双耳微时间差与空间环绕深度，耳机沉浸感最强"
    ),
    AUTO(
        id = "auto",
        displayName = "自动切换",
        shortLabel = "自动",
        description = "智能识别输出设备：外放自动使用柔和声场，接入耳机/蓝牙自动切换宽广立体声"
    );

    companion object {
        fun fromId(id: String): StereoMode =
            entries.find { it.id == id } ?: AUTO
    }
}
