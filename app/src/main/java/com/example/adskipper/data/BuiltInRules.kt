package com.example.adskipper.data

data class AppRule(
    val packageName: String,
    val appLabel: String,
    val viewIds: List<String> = emptyList(),
    val keywords: List<String> = emptyList()
)

object BuiltInRules {

    val APP_RULES: Map<String, AppRule> = listOf(
        AppRule("com.zhihu.android", "知乎", viewIds = listOf("com.zhihu.android:id/btn_skip")),
        AppRule("tv.danmaku.bili", "哔哩哔哩", viewIds = listOf("tv.danmaku.bili:id/count_down", "tv.danmaku.bili:id/skip")),
        AppRule("com.bilibili.app.in", "哔哩哔哩国际版", viewIds = listOf("com.bilibili.app.in:id/count_down")),
        AppRule("com.sina.weibo", "微博", viewIds = listOf("com.sina.weibo:id/tv_skip", "com.sina.weibo:id/skip_btn")),
        AppRule("com.netease.cloudmusic", "网易云音乐", viewIds = listOf("com.netease.cloudmusic:id/skipBtn", "com.netease.cloudmusic:id/ad_skip")),
        AppRule("com.taobao.taobao", "淘宝", viewIds = listOf("com.taobao.taobao:id/tv_close", "com.taobao.taobao:id/splash_skip")),
        AppRule("com.jingdong.app.mall", "京东", viewIds = listOf("com.jingdong.app.mall:id/skip", "com.jingdong.app.mall:id/ad_skip")),
        AppRule("com.sankuai.meituan", "美团", viewIds = listOf("com.sankuai.meituan:id/skip", "com.sankuai.meituan:id/close_btn")),
        AppRule("com.ss.android.ugc.aweme", "抖音", viewIds = listOf("com.ss.android.ugc.aweme:id/tt_splash_skip_btn")),
        AppRule("com.xingin.xhs", "小红书", keywords = listOf("跳过")),
        AppRule("com.coolapk.market", "酷安", viewIds = listOf("com.coolapk.market:id/skip_view")),
        AppRule("com.autonavi.minimap", "高德地图", viewIds = listOf("com.autonavi.minimap:id/skip_btn")),
        AppRule("com.baidu.searchbox", "百度", viewIds = listOf("com.baidu.searchbox:id/splash_skip"))
    ).associateBy { it.packageName }

    // 主流广告 SDK（穿山甲 / 优量汇 / 快手联盟 / 百度百青藤 / 通用命名）跳过控件 ID 特征
    val SDK_VIEW_ID_HINTS = listOf(
        "tt_splash_skip",
        "tt_splash_skip_btn",
        "csj_splash_skip",
        "gdt_splash_skip",
        "ksad_splash_skip",
        "ksad_splash_circle_skip",
        "bd_splash_skip",
        "splash_skip",
        "ad_skip",
        "skip_ad",
        "btn_skip",
        "tv_skip",
        "skip_btn",
        "skip_view",
        "iv_skip",
        "ad_close",
        "close_ad"
    )

    val EXACT_SKIP_KEYWORDS = setOf(
        "跳过",
        "跳过广告",
        "跳过 广告",
        "点击跳过",
        "关闭广告",
        "Skip",
        "Skip Ad",
        "Skip Ads"
    )

       val SKIP_REGEXES = listOf(
        Regex("^\\s*跳过(\\s*\\(?\\d+\\s*[sS秒]?\\)?)?\\s*$"),
        Regex("^\\s*\\d+\\s*[sS秒]?\\s*跳过\\s*$"),
        Regex("^\\s*跳过广告\\s*\\d*\\s*[sS秒]?\\s*$"),
        Regex("^\\s*Skip(\\s*Ads?)?(\\s*\\(?\\d+\\s*[sS]?\\)?)?\\s*$", RegexOption.IGNORE_CASE),
        Regex("^\\s*\\d+\\s*[sS]?\\s*Skip\\s*$", RegexOption.IGNORE_CASE)
    )

    )
}
