# JiuJiuwarp 2.1.8+26.2

玩家操作提示复用 jiujiu_fishing_ticket14_20261129:notice 的 ! 字形。缺少该资源的服可在 landmarks.yml 将 features.hint-icon 设为 false。原版默认传送与冷却文案自动精简，自定义文案沿用。发布公告、持续导航和控制台不加票根。

基于 JiuJiumc/DirectionHUD jiujiu/26.2 d4bfec0 与 JiuJiumc/AxPlayerWarps fix/jiujiuwarps-performance-20261204 3f3f3a6。保留两项目许可。仅包含服务器插件所需 common、paper、warp26 与配套资源，不包括 Fabric 或其他插件源码。

使用 JDK 25、Maven 3.9，在工程根目录执行 mvn -f warp26/pom.xml clean package。输出 warp26/target/JiuJiuwarp.jar。首次构建需访问 pom 中的依赖仓库。paper26/libs/jiujiulib-api-2.4.6.jar 为编译依赖，独立源码 ZIP 附带，GitHub 源码构建需补齐。运行依赖服内已有的 JiuJiuLib，地标统计图标的 CE 子包在 paper26/ce/jj_warp_marks_261218_6d91c2，消息与交互由服务端 Adventure API 提供，资源沿用原坐标 CE 包。

/jjwarp 打开玩家坐标；/jjwarp list 打开地标界面；/jjwarp create 使用相同发布表单；/jjwarpadmin 管理。config.yml 控制 J 点发布价格，landmarks.yml 控制 U 点、置顶、热度、权限组和功能开关，warps.yml 控制数据库及传送。数据库是合并后的唯一写入目标，shared-places.json 只用于首次导入，jjwarp_imports 保存导入标识。
