package com.tuxunworld.android

/**
 * Template / main-world isolation standard (v6.11.0,
 * user iron rule, three categories):
 * A main-world generated content never enters a
 *   template world (trees, ores, structures, spawns).
 * B shared systems are RETAINED in both, each with
 *   its own rules/data (map, music, ambience,
 *   weather, flight, teleport, naming, deletion,
 *   lighting, mining...) -- separation is not
 *   deletion of features.
 * C template-only content never enters the main
 *   world (model blocks, city data, scale).
 * Audit every future version against this table.
 */
object TemplateIsolation {

    data class Row(
        val category: String,
        val item: String,
        val guard: String
    )

    val TABLE: List<Row> = listOf(
        Row("A", "地形生成", "模板真实高程/主世界噪声,生成器分流"),
        Row("A", "生态地表生成", "模板地表映射/主世界生态判定"),
        Row("A", "树木/巨树/倒木", "模板专用区块,不种树"),
        Row("A", "植被花草/发光植物", "模板专用区块,无装饰生态层"),
        Row("A", "石头散布", "模板专用区块,无散布石"),
        Row("A", "矿石", "模板地下纯石无矿脉"),
        Row("A", "洞穴", "模板地下纯石无雕刻"),
        Row("A", "村庄", "stampVillages仅主世界"),
        Row("A", "大宅", "stampMansions仅主世界"),
        Row("A", "瞭望塔/守望者", "stampWatchtowers仅主世界,守卫随实体关"),
        Row("A", "野外地点", "stampExpeditionSites仅主世界"),
        Row("A", "€巨型图案", "stampGiantPattern仅主世界"),
        Row("A", "动物/鸟/水生刷新", "tickAnimals模板关清场"),
        Row("A", "怪物刷新", "tickMonsters模板关清场"),
        Row("A", "村民刷新", "tickVillagers模板关清场"),
        Row("A", "宝箱/战利品生成", "模板区块不生成,玩家放置保留"),
        Row("A", "星门/维度生成", "模板不生成,玩家系统不串"),
        Row("A", "活塞/矿车生成", "模板不生成,玩家合成放置保留"),
        Row("A", "钓鱼玩法生成", "模板不刷鱼群,玩家钓鱼保留"),
        Row("A", "夸张生成器", "模板新建强制关"),
        Row("A", "抽象生成器", "模板新建强制关"),
        Row("A", "生态概率菜单", "仅主世界新建"),
        Row("A", "种子地形", "模板地形不吃种子"),
        Row("A", "落叶粒子", "无树不落叶,shedLeaves模板关"),
        Row("A", "季节风化生成", "未实现,双双无"),
        Row("A", "成就类提示", "未实现,双双无"),
        Row("B", "大地图", "模板真实渲染/主世界生态色块,双双无标注无图例无文案"),
        Row("B", "小地图", "同大地图样式分流,无标注"),
        Row("B", "背景音乐", "两边保留"),
        Row("B", "环境音", "两边保留,按各自地表/生态选"),
        Row("B", "天气", "两边保留,模板同样晴雨雪"),
        Row("B", "昼夜", "两边保留,存档独立"),
        Row("B", "背包目录", "两边保留,模型块不进目录"),
        Row("B", "创造目录", "两边保留,模型块不进目录"),
        Row("B", "合成配方", "两边保留,配方不含模型块"),
        Row("B", "工具挖掘", "两边保留"),
        Row("B", "挖掘放置", "两边保留,模型块可挖掉自身不可目录放置"),
        Row("B", "方块掉落/掉落物", "两边保留"),
        Row("B", "经验", "两边保留"),
        Row("B", "饥饿食物", "两边保留"),
        Row("B", "床/死亡重生", "两边保留,模板回模板出生点"),
        Row("B", "种植", "两边保留,玩家种植"),
        Row("B", "飞行权限", "两边保留,创造飞行生存禁飞"),
        Row("B", "传送标点", "两边保留,标点存档独立,无文字"),
        Row("B", "世界命名", "两边保留,模板默认地名可改"),
        Row("B", "删除存档", "两边保留,双栏各自删"),
        Row("B", "光照/发光", "两边保留光照传播"),
        Row("B", "流体/游泳", "两边保留"),
        Row("B", "碰撞", "两边保留"),
        Row("B", "设置项", "两边保留,生成类设置仅主世界生效"),
        Row("B", "存档格式与迁移", "同格式,已删模板迁移主世界不丢档"),
        Row("B", "存档栏位", "模板库/图寻世界双栏"),
        Row("B", "新建入口", "模板仅模板库,主世界仅新建"),
        Row("B", "LAN联机同步", "同步模板id,旧端已删模板迁移"),
        Row("B", "出生点规则", "模板真实出生点/主世界种子出生"),
        Row("B", "已探索记录", "每存档独立,模板地图不压暗"),
        Row("B", "区块编辑叠加", "两边保留,编辑叠加生成地形"),
        Row("B", "崩溃日志", "两边保留,模板加载失败不崩档"),
        Row("B", "更新说明文案", "面向全体,分模板/主世界写清"),
        Row("B", "搜索筛选", "模板库筛选/背包搜索互不串"),
        Row("B", "难度模式", "生存/创造两边同规则"),
        Row("B", "准星信息", "两边保留方块名"),
        Row("B", "音效材质", "两边保留"),
        Row("B", "位置显示/区域名", "模板地表名/主世界生态名"),
        Row("B", "资产加载", "模板资产按需加载,删模板删资产"),
        Row("C", "模型方块", "VARIANTS隔离,不进目录/合成,主世界不生成"),
        Row("C", "道路拼接方块", "同模型方块隔离"),
        Row("C", "真名/城市数据", "模板数据不进主世界显示与生成"),
        Row("C", "比例尺", "仅模板详情滑杆与存档"),
        Row("C", "模板预览图", "仅模板库详情,真实渲染无标注")
    )

    /** Category A generated content allowed here? */
    fun mainWorldContent(world: World): Boolean =
        !world.isEarth && !world.isDimension

    /** Category A entity spawns allowed here? */
    fun entities(world: World): Boolean = !world.isEarth

    /** Category A leaf-shed particles allowed here? */
    fun ecologyFx(world: World): Boolean = !world.isEarth
}
