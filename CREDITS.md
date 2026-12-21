# 素材来源与授权（CREDITS）

TuxunWorld 的代码以 GPLv3 发布。本文件逐项记录 v1.11.0 起随包分发的
第三方素材：全部为 CC0 1.0（公共领域奉献），可商用、可再分发、无需署名；
记录在此是为了让任何人都能核对来源。游戏代码、玩法与界面为原创实现，
不包含任何其他游戏的贴图、音效或品牌元素。

CC0 1.0 法律文本：https://creativecommons.org/publicdomain/zero/1.0/

## 方块贴图（assets/textures/atlas.png）

来源站：ambientCG（https://ambientcg.com），全站素材 CC0 1.0
（https://docs.ambientcg.com/license/）。取每个材质的 1K JPG Color 图，
经裁切、调色与轻微色阶化后拼成 128px 瓦片图集；生成脚本见
`tools/build_atlas.py`。逐项如下（素材页为 https://ambientcg.com/a/<编号>）：

| 素材编号 | 用途 |
| --- | --- |
| Grass004 | 草方块顶面、丛林草、仙人掌底纹 |
| Ground103 | 泥土、草方块侧面 |
| Ground048 | 耕地（干/湿） |
| Ground054 | 沙 |
| Rock030 | 石头、矿石底纹、基岩 |
| Bark014 | 原木侧面、篝火底纹 |
| Planks037A | 木板、工作台、门、宝箱、床侧、原木顶面底纹 |
| Bricks097 | 红砖 |
| Bricks083 | 石砖、砂岩 |
| Gravel043 | 碎石 |
| Snow013 | 雪 |
| Ice003 | 冰 |
| Fabric019 | 羊毛、床面 |
| ScatteredLeaves009 | 树叶（色相调绿）、浆果丛底纹 |

玻璃、水、矿石斑点、火把、作物等细节在上述底纹之上由脚本绘制，
或为纯程序绘制（无第三方来源）。

## 音效（assets/sounds/*.ogg）

全部经响度统一（loudnorm）与裁剪后打包，原始文件如下：

### Kenney — Impact Sounds（CC0）
页面：https://kenney.nl/assets/impact-sounds
- impactMining_000.ogg → break.ogg（挖掘）
- impactWood_light_000.ogg → place.ogg（放置）
- footstep_grass_000/001/002.ogg → step0/1/2.ogg（脚步）
- impactSoft_medium_000.ogg → jump.ogg（跳跃落地）
- impactPunch_medium_000.ogg → monster_hit.ogg（怪物攻击）
- impactMetal_medium_000.ogg → tool_break.ogg（工具损坏）
- v6.86.0 全新材质音效（同包 CC0，2026-12-16 下载，
  https://kenney.nl/assets/impact-sounds）：
  impactMining_000/001/002 → dig_stone0/1/2（挖石）
  impactWood_light_000/001/002 → dig_wood0/1/2（挖木）
  impactSoft_medium_000/001/002 → dig_soil0/1/2（挖土沙叶）
  impactGlass_light_000/001/002 → dig_glass0/1/2（挖玻璃）
  impactMetal_light_000/001/002 → dig_ore0/1/2（挖矿石）
  impactWood_heavy_000/001/002 → break_wood0/1/2（破木）
  impactGlass_heavy_000/001/002 → break_glass0/1/2（破玻璃）
  impactMetal_heavy_000/001/002 → break_ore0/1/2（破矿石）
  impactSoft_heavy_000/001/002 → break_soil0/1/2（破土沙雪叶）
  impactPlank_medium_000/001/002 → break_plank0/1/2（木板）
  footstep_grass_000/001/002 → step_grass0/1/2（草地脚步）
  footstep_snow_000/001/002 → step_snow0/1/2（雪沙脚步）
  footstep_wood_000/001/002 → step_wood0/1/2（木面脚步）
  footstep_concrete_000/001/002 → step_stone0/1/2（石面脚步）
  footstep_carpet_000/001/002 → step_carpet0/1/2（软面脚步）

### Kenney — Interface Sounds（CC0）
页面：https://kenney.nl/assets/interface-sounds
- click_001.ogg → click.ogg（界面点击）
- confirmation_003.ogg → pickup.ogg（拾取）
- confirmation_001.ogg → craft.ogg（合成）
- error_001.ogg → denied.ogg（材料不足）

### rubberduck — 80 CC0 creature SFX（CC0，OpenGameArt）
页面：https://opengameart.org/content/80-cc0-creature-sfx
- monster_01.ogg → monster_warn.ogg（怪物攻击前摇警告）
- roar_02.ogg → monster_die.ogg（怪物死亡）
- roar_03.ogg → death.ogg（玩家死亡）
- hurt_01.ogg → hurt.ogg（受伤）
- eat_02.ogg → eat.ogg（进食）
- burble_01.ogg → splash.ogg（落水）
- cute_01.ogg → sleep.ogg（睡觉）

### Ylmir — Rain (loopable)（CC0，OpenGameArt）
页面：https://opengameart.org/content/rain-loopable
- 1.ogg 前 12 秒（首尾淡入淡出）→ rain.ogg（雨声循环）

## v1.15.0 新增瓦片（图集第 6 行，40–45 号）

红蘑菇、棕蘑菇、黄花、蓝花、枯灌木、芦苇六个瓦片为本项目原创
程序绘制（`tools/extend_atlas_v115.py`，像素风与写实风各一份），
无第三方素材来源。村民模型为程序配色方块模型，同样为原创。

## v1.18.0 新增瓦片（图集第 7 行，48 号）

瀑布水帘瓦片为本项目原创程序绘制（`tools/paint_v118_tiles.py`，
像素风与写实风各一份），无第三方素材来源。瀑布水声复用上文
Ylmir 的 CC0 雨声循环录音，按距离衰减播放。

## v1.19.0 新增瓦片（图集第 7 行，49 号）

附魔台瓦片为本项目原创程序绘制（`tools/paint_v119_tiles.py`，
像素风与写实风各一份），无第三方素材来源。升级/附魔音效复用
上文 Kenney Interface Sounds 的 CC0 confirmation_001.ogg。

## v1.20.0 新增瓦片（图集第 7 行，50–55 号）

星门、星砂、熔纹岩、熔晶矿石、熔岩、熔晶块六个瓦片为本项目原创
程序绘制（`tools/paint_v120_tiles.py`，像素风与写实风各一份），
无第三方素材来源。熔岩兽模型为程序配色方块模型，同样为原创。

## v1.23.0 新增瓦片（图集第 8 行，56–63 号）

星辉线（灭/亮）、星辉开关（关/开）、星辉压力板（松/压）、星辉灯（灭/亮）
八个瓦片为本项目原创程序绘制（`tools/paint_v123_tiles.py`，像素风与写实风
各一份），无第三方素材来源。图集由 8×7 扩为 8×8，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。

## v1.24.0 新增瓦片（图集第 9 行，64–68 号）

藤蔓、雨林草（顶/侧）、大叶植物、雨林花五个瓦片为本项目原创
程序绘制（`tools/paint_v124_tiles.py`，像素风与写实风各一份，
植物瓦片透明底），无第三方素材来源。图集由 8×8 扩为 8×10，
旧瓦片编号不变；双图集保持 256 色调色板 PNG。鹦鹉与林蛙为
程序配色方块模型，同样为原创。

## v1.25.0 新增瓦片（图集第 9 行，69–79 号）

樱花叶、竹子、枫叶、粉珊瑚、橙珊瑚、钟乳石、玄武岩、红树根、
菌盖、菌丝土、积雪层十一个瓦片为本项目原创程序绘制
（`tools/paint_v125_tiles.py`，像素风与写实风各一份，竹子与
珊瑚透明底），无第三方素材来源。兔子、螃蟹、山羊为程序配色
方块模型，同样为原创。

## v1.26.0 新增瓦片（图集第 11 行，80–85 号）

活塞侧面、推面、黏性推面、背面、伸出正面（杆孔）、活塞头侧面
六个瓦片为本项目原创程序绘制（`tools/paint_v126_tiles.py`，
像素风与写实风各一份），无第三方素材来源。图集由 8×10 扩为
8×11，旧瓦片编号不变；双图集保持 256 色调色板 PNG。活塞与
黏性活塞的机制、配方与命名为本项目原创设计。

## v1.27.0 新增瓦片（图集第 11–12 行，86–91 号）

直轨、弯轨、坡轨、动力轨（断电/通电）、矿车六个瓦片为本项目原创
程序绘制（`tools/paint_v127_tiles.py`，像素风与写实风各一份），
无第三方素材来源。图集由 8×11 扩为 8×12，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。轨道与矿车的机制、配方与命名为
本项目原创设计，矿车模型为程序配色方块模型，同样为原创。

## v1.30.0 新增瓦片（图集第 12–13 行，92–102 号）

红/蓝/黄/绿彩色羊毛、砖瓦、木窗、石柱侧面与顶面、木梁侧面与
端面、灯笼十一个瓦片为本项目原创程序绘制
（`tools/paint_v130_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集由 8×12 扩为 8×13，旧瓦片编号不变；双图集保持
256 色调色板 PNG。建筑方块与石匠职业的机制、配方、交易与命名
为本项目原创设计。

## v1.36.0 新增瓦片（图集第 13–14 行，103–108 号）

红/蓝地毯、篱笆门、烟囱砖、青/粉玻璃六个瓦片为本项目原创
程序绘制（`tools/paint_v136_tiles.py`，像素风与写实风各一份），
无第三方素材来源。图集由 8×13 扩为 8×14，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。建筑方块、村民第四档交易与村庄
广场（集市摊位/水井/路灯）的机制、配方、交易与命名为本项目
原创设计。

## v1.38.0 新增瓦片（图集 109–111 号）

书架、画框、花盆三个瓦片为本项目原创程序绘制
（`tools/paint_v138_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×14，109–111 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。竹熊、珊瑚鱼、熔纹兽与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.40.0 新增瓦片（图集 112–114 号）

木桌、木椅、长凳三个瓦片为本项目原创程序绘制
（`tools/paint_v140_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集由 8×14 扩为 8×15，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。枫叶鹿、菇帽兽与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.42.0 新增瓦片（图集 115–118 号）

柜子、苔石墙、砖墙、原木台阶四个瓦片为本项目原创程序绘制
（`tools/paint_v142_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×15，115–118 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。土拨鼠、芦苇鹭与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.44.0 新增瓦片（图集 119–122 号）

黄、绿、紫、白地毯四个瓦片为本项目原创程序绘制
（`tools/paint_v144_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集由 8×15 扩为 8×16，旧瓦片编号不变；双图集保持
256 色调色板 PNG。岩燕、岩獾与建筑方块的机制、配方与命名为
本项目原创设计。

## v1.46.0 新增瓦片（图集 123 号）

苔纹石砖瓦片为本项目原创程序绘制
（`tools/paint_v146_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×16，123 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。苔纹石砖的机制、配方与命名为
本项目原创设计。

## v1.47.0 新增瓦片（图集 124 号）

蓝纹石砖瓦片为本项目原创程序绘制
（`tools/paint_v147_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×16，124 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。蓝纹石砖的机制、配方与命名为
本项目原创设计。

## v1.49.0 新增瓦片（图集 125 号）

枫木台阶瓦片为本项目原创程序绘制
（`tools/paint_v149_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×16，125 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。红树獭、沙泉跳鼠与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.51.0 新增瓦片（图集 126 号）

展示柜瓦片为本项目原创程序绘制
（`tools/paint_v151_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×16，126 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。樱花刺猬、冰原企鹅与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.53.0 新增瓦片（图集 127 号）

青石台阶瓦片为本项目原创程序绘制
（`tools/paint_v153_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×16，127 为最后一格空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。沙丘耳狐、苔背树獭与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.55.0 新增瓦片（图集 128 号）

樱木台阶瓦片为本项目原创程序绘制
（`tools/paint_v155_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集由 8×16 扩到 8×17，128 为新行首格，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。雪原长毛牦牛、草原弹跳羚与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.57.0 新增瓦片（图集 129 号）

石砖台阶瓦片为本项目原创程序绘制
（`tools/paint_v157_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，129 为原有空槽，旧瓦片编号不变；
双图集保持 256 色调色板 PNG。竹林小熊猫、菌菇蜗牛与建筑方块的
机制、配方与命名为本项目原创设计。

## v1.59.0 新增瓦片（图集 130 号）

竹木台阶瓦片为本项目原创程序绘制
（`tools/paint_v159_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，130 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。枫林松鼠、
芦滩河狸与建筑方块的机制、配方与命名为本项目原创设计。

## v1.61.0 新增瓦片（图集 131 号）

苔纹台阶瓦片为本项目原创程序绘制
（`tools/paint_v161_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，131 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。滩涂跳跳鱼、
石林穿山甲与建筑方块的机制、配方与命名为本项目原创设计。

## v1.63.0 新增瓦片（图集 132 号）

蓝纹台阶瓦片为本项目原创程序绘制
（`tools/paint_v163_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，132 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。峡谷蹄兔、
草甸鼠兔与建筑方块的机制、配方与命名为本项目原创设计。

## v1.65.0 新增瓦片（图集 133 号）

沙岩台阶瓦片为本项目原创程序绘制
（`tools/paint_v165_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，133 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。冰川海豹、
绿洲沙鼠与建筑方块的机制、配方与命名为本项目原创设计。

## v1.67.0 新增瓦片（图集 134 号）

玄武岩台阶瓦片为本项目原创程序绘制
（`tools/paint_v167_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，134 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。雨林巨嘴鸟、
沙漠骆驼与建筑方块的机制、配方与命名为本项目原创设计。

## v1.69.0 新增瓦片（图集 135 号）

木遮阳篷瓦片为本项目原创程序绘制
（`tools/paint_v169_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×17，135 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。樱羽雉、
雪原驯鹿与建筑方块的机制、配方与命名为本项目原创设计。

## v1.71.0 新增瓦片（图集 136 号）

石栏杆瓦片为本项目原创程序绘制
（`tools/paint_v171_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集由 8×17 扩到 8×18，136 为新行首格，旧瓦片编号
不变；新瓦片映射进现有 256 色调色板，旧瓦片像素不变。草原
狐獴、熔岩蝾螈与建筑方块的机制、配方与命名为本项目原创设计。

## v1.78.0 新增瓦片（图集 137 号）

木拱桥面瓦片为本项目原创程序绘制
（`tools/paint_v178_tiles.py`，像素风与写实风各一份），无第三方
素材来源。图集保持 8×18，137 为原有空槽，旧瓦片编号不变；
新瓦片映射进现有 256 色调色板，旧瓦片像素不变。珊瑚海龟、
丛林貘与建筑方块的机制、配方与命名为本项目原创设计。

## v4.0.0 光影专项（无第三方代码/素材）

双通道（天光/方块光 0..15）逐格衰减洪泛、平滑光照的规则
概念参考了体素光照的通用模型（Luanti 引擎同类机制，其代码
为 LGPL-2.1+，见 https://docs.luanti.org/for-creators/licensing/）；
本项目只学规则、未复制任何代码，光照引擎为原创实现。太阳
阴影使用通用 shadow map + PCF 3x3 软边（Reeves、Salesin、
Cook 1987 年公开技术），水面反射/焦散/高度雾为原创着色器
实现。本版未引入任何第三方代码、贴图或音效。

## v4.1.0 质量素材批（真彩色图集 + 环境声 + 音乐）

写实图集（assets/textures/atlas.png）用上文同一批
ambientCG CC0 材质重新生成：Grass004、Ground103、
Ground048、Ground054、Rock030、Bark014、Planks037A、
Bricks097、Bricks083、Gravel043、Snow013、Ice003、
Fabric019、ScatteredLeaves009（素材页为
https://ambientcg.com/a/<编号>，全站 CC0 1.0 见
https://docs.ambientcg.com/license/，2026-12-15 复核）。
本版去掉色阶化与 256 色调色板量化、改为真彩色，
自然瓦片做边缘环绕混合减平铺接缝；生成脚本见
`tools/build_atlas_v410.py`。40 号以后原创瓦片原样保留，
像素风图集不变。

环境声与音乐为本项目原创程序合成，无采样、无第三方
旋律，生成脚本见 `tools/build_audio_v410.py`：

- 环境声（48 秒立体声无缝循环）：amb_forest_day
  （林间白日鸟鸣）、amb_forest_night（虫鸣与猫头鹰）、
  amb_jungle（雨林）、amb_desert（沙漠风）、amb_snow
  （雪原风）、amb_ocean（海岸浪）、amb_cave（洞穴滴水）、
  amb_swamp（沼泽蛙鸣）。
- 音乐（原创生成式器乐，约 100 秒）：music_day（白日）、
  music_night（夜晚）、music_menu（主菜单）。

逐格微变体为着色器内哈希染色，无新增素材。

真实地球·冰岛模板（v6.8.0）：海岸线/冰川/河流数据来自
Natural Earth 10m（https://www.naturalearthdata.com/，
公有领域，可任意使用再分发）；高程来自 Mapzen/Tilezen
Terrarium 地形瓦片（SRTM/GMTED/ETOPO 公开高程合成，
开放数据，署名见 https://github.com/tilezen/joerd/blob/master/docs/data-sources.md）。
湖泊/部分河流/火山地热位置为本项目手工近似。
模板文件 assets/earth/iceland_height.gz、
iceland_biome.gz、iceland_preview.png，2026-12-16 构建。

水寨镇模板已于 v6.11.0 下架（还原度不足），相关数据与资产已删除；旧存档迁移为图寻世界。建筑/道路模型方块贴图为原创程序绘制，保留仅为旧存档编辑兼容。

真实地球·北京二环模板（v6.12.0）：建筑轮廓/道路/水系/绿地/名称数据
© OpenStreetMap contributors，ODbL 1.0
（https://www.openstreetmap.org/copyright），经 Geofabrik 北京市提取包
（OSM 数据时间 2026-12-14）离线烘焙为矢量模板资产
assets/earth/beijing_ring2 与预览图 beijing_preview.png，
2026-12-16 构建，脚本 tools/bake_beijing.py。烘焙资产属 ODbL 衍生
数据库，按 ODbL 相同方式共享，与 GPLv3 代码分开标注；
高度推断与立面样式为本项目原创规则。开源对照台账（只学思路、
未移植代码）：Arnis（Apache-2.0）语义烘焙分层、VoxCity（MIT）
语义网格、OSM2World（MIT）Simple 3D Buildings 标签、
Tellus（LGPL-3.0）比例尺与标点传送交互、CityBuilder（MIT）
高清城市地图预览。

真实地球·上海内环模板（v6.22.0）：建筑轮廓/道路/水系/绿地/名称数据
© OpenStreetMap contributors，ODbL 1.0
（https://www.openstreetmap.org/copyright），经 Geofabrik 上海市提取包
离线烘焙为矢量模板数据包 shanghai_inner（按需下载，不随 APK 分发）
与预览图 assets/earth/shanghai_preview.png，2026-12-16 构建，
脚本 tools/bake_shanghai.py。烘焙数据包属 ODbL 衍生数据库，
按 ODbL 相同方式共享，与 GPLv3 代码分开标注；高度推断与
立面样式为本项目原创规则，开源对照台账同北京条目。

地球 1:1 模板（v6.500.0 起建设）：L0 全球粗格
assets/earth/earth_l0_elev 与预览图 earth_preview.png
由 Mapzen/Tilezen Terrarium 地形瓦片 z5（SRTM/GMTED/ETOPO
公开高程合成，含海底，开放数据，署名见
https://github.com/tilezen/joerd/blob/master/docs/data-sources.md）
离线重采样为 2160x1080 等距圆柱格，2026-12-20 构建。
后续数据源台账见 EARTH-1TO1-DESIGN.md。

## 界面槽位

经典槽位为原创重绘（浅灰面板、深灰格面、深上左白下右），无第三方素材。

- earth_preview.jpg — NASA Blue Marble 真彩地表（MODIS，公有领域）+ Terrarium 海底深度/山体阴影合成，2026-12-21

- GeoNames cities15000 place names (CC BY 4.0, https://www.geonames.org) — Earth place pack earth_places_l1, shipped in-APK as assets/earth/earth_places since v6.512.0 (also downloadable).

- 梅州道路建筑包 earth_meizhou_city（v6.506.0，地球 1:1 模板按需下载，
  不随 APK 分发）：道路与建筑轮廓数据 © OpenStreetMap contributors，
  ODbL 1.0（https://www.openstreetmap.org/copyright），经 Overpass API
  取梅州出生点周边约 6×6km（OSM 数据时间 2026-12-20）离线烘焙，
  脚本 tools/bake_earth_meizhou.py。烘焙数据包属 ODbL 衍生数据库，
  按 ODbL 相同方式共享，与 GPLv3 代码分开标注；建筑高度有标签用
  标签、无标签按层数或类型估算，估算口径写在包内说明行。

- 地球 1:1 国境线 assets/earth/earth_borders（v6.508.0）：国界数据来自
  Natural Earth 50m（https://www.naturalearthdata.com/，公有领域），
  经 world-atlas 拓扑提取共享国界弧、简化约 1 公里离线烘焙，
  脚本 tools/bake_earth_borders.py。

- 梅州细高程包 earth_meizhou_elev（v6.509.0，地球 1:1 模板按需下载，
  不随 APK 分发）：高程来自 Mapzen/Tilezen Terrarium 地形瓦片 z12
  （SRTM/GMTED/ETOPO 公开高程合成，源分辨率约 30 米级，开放数据，
  署名见 https://github.com/tilezen/joerd/blob/master/docs/data-sources.md），
  覆盖梅州出生点周边约 78×78 公里，离线重采样为瓦片金字塔第 7 级
  （38.2 米/像素）16 片高程瓦片，脚本 tools/bake_earth_meizhou_elev.py，
  2026-12-21 构建。源数据个别空洞尖峰（内陆负高程格）以邻近格填充。

- 地球 1:1 真实道路三层（v6.513.0）：①随包全球主干道路/铁路骨架
  assets/earth/earth_roads 来自 Natural Earth 10m roads/railroads
  （https://www.naturalearthdata.com/，公有领域），简化烘焙，
  脚本 tools/bake_earth_roads.py；随包地名 assets/earth/earth_places
  来自 GeoNames（CC BY 4.0，https://www.geonames.org），含中文别名，
  脚本 tools/bake_earth_places.py。②预烘焙城市包与③按需下载包：
  道路与建筑轮廓数据 © OpenStreetMap contributors，ODbL 1.0
  （https://www.openstreetmap.org/copyright），经 Overpass API 取
  各城市/村镇周边离线烘焙或游戏内按需下载缓存，脚本
  tools/bake_earth_city.py。烘焙/缓存数据包属 ODbL 衍生数据库，
  按 ODbL 相同方式共享，与 GPLv3 代码分开标注；建筑高度有标签用
  标签、无标签按层数或类型估算。全球街道级数据不可能全随 APK
  分发，未下载地区只有骨架路网与生成兜底肌理，不宣称真实街道。
