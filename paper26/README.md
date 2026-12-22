# JiuJiuwarp 2.1.14-dev.1+26.2

测试线的玩家坐标列表使用外置 CE 字体 `jj_post_261223:board`。仅更改列表标题的字体引用，仍需保留旧版坐标资源供设置页和置顶卡使用。先准备这两套资源，再和该 JAR 一起停服更新并重发客户端包。

全服常驻 HUD 默认关闭。config.json 的 hud 对象可添加 "display-enabled": true 恢复个人显示设置。省略或设置为 false 时，所有玩家均不显示常驻信息栏，创建表单仍显示坐标、方向和角度。

已安装 PlugManX 3.2.1 时，热重载或卸载会检查地标交易、队列和数据库预留位置。存在未完成任务时拒绝本次操作，结算完成后可重试。直接执行 disable 的命令另有保护。出现后续取消且插件仍启用时，20 tick 后恢复接单。插件停用不再等待钱包。外部强制中断时若出现 pending-*.json，先核对流水与地标数据，不能直接删除凭据或重复扣款。

PlugManX 3.2.1 的公开 API 缺少注销方法，接入前会验证是否能移除本插件的卸载钩子。接入失败时控制台会警告，此时应等交易完成后停服更新。

顶踩在确认页显示共用的冷却时间，冷却中再次操作显示剩余整秒（向上取整）。沿用 vote-cooldown-seconds。已有 landmarks.yml 需要设置 features.rating 为 false 才会隐藏星级和评分按钮，历史记录保留。

全服坐标按实际置顶数量分页。有置顶的页面首排 7 格为置顶，下面 21 格为普通坐标。置顶排用完后恢复每页 28 格。更新 paper26/ce/jj_coords_261218_c19936a 里的 menu.json 和 places.png 并重发客户端包。旧资源环境可临时关闭 features.pin-section。

地标头颅的中文置顶标签复用现有 nameplates:default、jiujiu_island_arrival_20261117:icons 和 jj_coords_261218_c19936a:menu。旧版默认「置顶」自动显示为「置顶卡」。缺少字体时在 landmarks.yml 设置 features.pin-card 为 false，使用文字。其他自定义标签沿用原文。仅改变显示，无新物品或资源包。

玩家操作提示复用 jiujiu_fishing_ticket14_20261129:notice 的 ! 字形。缺少该资源的服可在 landmarks.yml 将 features.hint-icon 设为 false。原版默认传送与冷却文案自动精简，自定义文案沿用。发布公告、持续导航和控制台不加票根。

基于 JiuJiumc/DirectionHUD jiujiu/26.2 d4bfec0 与 JiuJiumc/AxPlayerWarps fix/jiujiuwarps-performance-20261204 3f3f3a6。保留两项目许可。仅包含服务器插件所需 common、paper、warp26 与配套资源，不包括 Fabric 或其他插件源码。

使用 JDK 25、Maven 3.9.16，在工程根目录执行 `mvn -f warp26/pom.xml clean package`。输出 `warp26/target/JiuJiuwarp.jar`。首次构建需访问 pom 中的依赖仓库。目标为 Folia API 26.2.build.7-beta。

独立源码 ZIP 附带 `paper26/libs/jiujiulib-api-2.4.6.jar` 和 `paper26/libs/PlugManX-3.2.1.jar`，仅供编译和测试，均不会打入插件。直接从 GitHub 构建需自行补齐这两个文件。运行依赖服内已有的 JiuJiuLib，PlugManX 为可选集成。地标统计图标的 CE 子包在 paper26/ce/jj_warp_marks_261218_6d91c2，消息与交互由服务端 Adventure API 提供，资源沿用原坐标 CE 包。

/jjwarp 打开玩家坐标；/jjwarp list 打开地标界面；/jjwarp create 使用相同发布表单；/jjwarpadmin 管理。config.yml 控制 J 点发布价格，landmarks.yml 控制 U 点、置顶、热度、权限组和功能开关，warps.yml 控制数据库及传送。数据库是合并后的唯一写入目标，shared-places.json 只用于首次导入，jjwarp_imports 保存导入标识。
