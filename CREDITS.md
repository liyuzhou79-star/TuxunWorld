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
