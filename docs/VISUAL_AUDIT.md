# 视觉访谈逐题核对

2026-12-20 · design/visual-redesign · 基准提交 55d5859

**尚未全部完成。** [访谈记录](VISUAL_INTERVIEW.md) 的 Q1–80 中，17 项达到当前原型要求，53 项部分完成，5 项未见实现，4 项待视觉验收，1 项被后续决策取代。Q81 单列。按题计数，不按开发工时或子功能加权。

核对范围为新版 D 与本机工作台。原型达标表示该题的主要可见行为已实现，正式发布、跨设备同步与真实数据另验。部分完成包括只有演示数据、缺子功能或尚未与后台打通的情况。审美题保留给本人验收。[第一里程碑](VISUAL_M1.md) 和 [开发记录](PROGRESS.md) 用于核对沿革。

## 后续指示优先

- 首页只展示个人入口，文章、笔记、生活分开。早期左右资料栏、日历及播放器常驻的设想已调整。统一采用海湾首页与窗边栏目排版，栏目切换沿用同一背景，原有对照入口仍在。
- Q8 水滴、涟漪已被星尘、柔光和背景粒子扰动取代。Q16 不加“查看更多”。Q55 按 I，不加陪伴角色。Q59 按无交互音处理。Q78 按统一版本执行。
- 用户后补的热力图日贡献、圆环进度回顶、首页双击防误选、星尘、唱片随播放转动均通过本轮原型复测。主动切换壁纸或主题仍会改变背景。栏目过渡是否足够自然需本人判断。

## 建议优先处理

1. **真实数据准确性**。先核对 [edition.ts](../apps/web/studio/edition.ts) 的列表分页及分类映射。将热力图与归档改用全量统计，接通系列和笔记来源，防止将未加载日期显示成零贡献。
2. **可保存的站点配置**。将本机配置接入正式后台的权限、媒体、版本与回滚流程。验证换浏览器可见、冲突保护、旧配置兼容和恢复。正式替换须另行确认。
3. **按模块补齐**。优先完成阅读与 Markdown、笔记、影音旅行、社区，再拆分 AI、离线和同步的接口与验收任务。最后进行 V11 跨端、可访问性和性能回归。

## 逐题证据

点击文件名可检查源码。题意来自访谈记录，后续更改见最右列。

### 首页

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q1 | F | 支持固定、随机、轮播、按时段与视频背景，后台可配置。 | 部分完成 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 固定壁纸、本机图片、深浅切换可用。缺随机、轮播、视频和独立时段计划。 |
| Q2 | ABCDE | 日系海岸、城市、室内、雨雪场景及动漫人物均可作为背景。 | 部分完成 | [theme](../apps/web/studio/theme.ts) · 海湾、窗边、车站可选，支持导入图片。雨雪等正式素材与授权未齐。 |
| Q3 | E | 布局可按单张图独立配置。 | 部分完成 | [theme](../apps/web/studio/theme.ts) · 焦点随当前配置保存，换预设会重置。没有逐图保存的布局档案。 |
| Q4 | H | 首页各部分均可自定义。 | 部分完成 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 署名、头像显隐、社交、栏目、粒子可改。模块位置、独立头像上传和自由编排未齐。 |
| Q5 | FD | 首页句子支持自定义或一言，采用淡入淡出。 | 部分完成 | [WelcomePage](../apps/web/studio/WelcomePage.vue) · 可填静态简介，缺一言来源与换句淡入淡出。 |
| Q6 | CF | 参考 Innei，导航起初透明，随后转为磨砂。 | 部分完成 | [panorama](../apps/web/studio/panorama.css) · 首页透明导航已做，未见根据滚动连续切换磨砂的完整逻辑。 |
| Q7 | ABEF | 支持浮尘、萤火、指针互动与季节粒子。 | 部分完成 | [SeaBreeze](../apps/web/studio/SeaBreeze.vue) · 浮尘、点击扰动和星尘已做，缺独立萤火及季节方案。 |
| Q8 | ADE | 保留系统光标，加入涟漪与视差。 | 原型达标 | [WelcomePage](../apps/web/studio/WelcomePage.vue) · 依后续确认，用柔光星尘取代涟漪。系统光标和桌面视差保留，见 Studio、SeaBreeze。 |
| Q9 | DE | 半幅插画可按区块独立配置。 | 未见实现 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 没有逐区块的半幅插画配置。 |
| Q10 | ADL | 清新治愈、精致高级、自然通透。 | 待验收 | [panorama](../apps/web/studio/panorama.css) · 全屏插画、透明署名、留白已落地，艺术方向需本人验收。 |

### 文章与阅读

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q11 | A | 文章采用列表与右侧栏，侧栏省去个人资料。 | 原型达标 | [ArticleShelf](../apps/web/studio/ArticleShelf.vue) · 桌面列表配右栏 ArticleRail，无个人资料。窄屏重排。 |
| Q12 | E | 支持布局切换，默认文字在左。 | 原型达标 | [ArticleShelf](../apps/web/studio/ArticleShelf.vue) · 默认文字左、封面右，可切换网格。 |
| Q13 | BF | 浅色低透明度，材质、透明度和模糊可配。 | 部分完成 | [panorama](../apps/web/studio/panorama.css) · 已有浅色内容底和菜单材质，未开放材质、透明度、模糊设置。 |
| Q14 | ABDFG | 封面支持上传、正文首图、分类图库、URL 和裁切。 | 部分完成 | [edition](../apps/web/studio/edition.ts) · 有封面与演示图，正式后台有媒体能力。首图提取、分类图库和裁切策略未串联。 |
| Q15 | BC | 多级分类与独立系列专栏并存。 | 部分完成 | [series](../apps/web/studio/series.ts) · 有分类和演示系列，缺真实多级树与系列管理。 |
| Q16 | B | 悬停时左侧显示分类，右侧显示文章标题，省去「查看更多」。 | 原型达标 | [ArticleMenu](../apps/web/studio/ArticleMenu.vue) · 鼠标悬停左侧分类、右侧标题，支持键盘与触控预览，无查看更多。 |
| Q17 | ACFHK | 提供分类、归档、系列、搜索和热力图。 | 部分完成 | [ArticleRail](../apps/web/studio/ArticleRail.vue) · 有分类、月份、系列、搜索和热力图。按已加载条目统计，真实系列和全量聚合缺失。 |
| Q18 | E | 文章页头可逐篇配置。 | 未见实现 | [EssayPage](../apps/web/studio/EssayPage.vue) · 文章共用页头，未见逐篇版式配置。 |
| Q19 | BCD | 普通文章右侧目录，系列文章左侧章节、中央正文、右侧目录，两者可切换单栏专注模式。 | 部分完成 | [EssayPage](../apps/web/studio/EssayPage.vue) · 普通目录、系列章节和专注模式已做，api 模式明确跳过系列分组。 |
| Q20 | CEF | 保留两侧背景，正文默认不透明，访客可调透明度与护眼、羊皮纸、夜间主题。 | 部分完成 | [ReadingSettings](../apps/web/studio/ReadingSettings.vue) · 有正文区域、两侧壁纸及明暗模式。缺阅读透明度、护眼和羊皮纸选项。 |
| Q21 | 全部 | Markdown 支持带文件名的 macOS 风格代码窗口、复制、高亮、差异、折叠、标签页、全屏，以及数学公式、Mermaid、提示框、灯箱、步骤与自定义扩展。 | 部分完成 | [MarkdownReader](../packages/markdown/src/components/MarkdownReader.vue) · 有高亮、复制、公式和 Mermaid。文件名窗口、差异、折叠、多标签、全屏、提示框、灯箱、步骤等未全覆盖。 |
| Q22 | ABCDFGHJL | 支持阅读进度、目录、续读提示、排版调整、专注模式、阅读用时、AI 摘要、PDF 和 Markdown。 | 部分完成 | [ReadingTools](../apps/web/studio/ReadingTools.vue) · 进度、目录、续读、排版、专注、用时、Markdown 下载和打印已做。缺 AI 摘要和独立 PDF 导出。 |
| Q23 | BCEFGIJK | 提供版权信息、点赞、收藏、上一篇与下一篇、相关文章、评论、历史、章节和回到顶部。 | 部分完成 | [EssayPage](../apps/web/studio/EssayPage.vue) · 有前后篇、演示章节与进度回顶，版权、点赞收藏、推荐、评论和历史未齐。 |
| Q24 | EF | 支持混搭字体，可配置。 | 部分完成 | [ReadingSettings](../apps/web/studio/ReadingSettings.vue) · 首页有字体选项，阅读工具仅调字号、行距和宽度，缺分区字体组合。 |

### 笔记

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q25 | ABDFGH | 笔记用于学习、代码片段、Wiki、开发、复习及私密记录。 | 部分完成 | [NoteLibrary](../apps/web/studio/NoteLibrary.vue) · 有学习笔记与代码内容，api 按文章分类识别笔记，独立 Wiki、复习流程和私密权限未齐。 |
| Q26 | EB | 结合书架与 Obsidian 风格。 | 原型达标 | [NoteLibrary](../apps/web/studio/NoteLibrary.vue) · 书架、笔记本、关联图和阅读页已成形，关系数据仍需接入。 |
| Q27 | ABEG | 支持学习、纸张、动漫和图书馆主题。 | 未见实现 | [NoteLibrary](../apps/web/studio/NoteLibrary.vue) · 未见四套可选的笔记阅读主题。 |
| Q28 | 全部 | 支持嵌套笔记本、标签、反向链接、关系图、目录、搜索、历史、置顶、Markdown 与 Obsidian 导入、附件、PDF、版本与拖拽。 | 部分完成 | [NoteGraph](../apps/web/studio/NoteGraph.vue) · 有笔记本、关系图、目录、搜索。嵌套、真实反链、历史置顶、导入附件、版本与拖拽未齐。 |
| Q29 | BCEFG | 支持内容转换、引用、搜索、链接与分享。 | 部分完成 | [NotePage](../apps/web/studio/NotePage.vue) · 有搜索、链接与直达，内容互转、引用和分享流程未齐。 |
| Q30 | ABCDGI | 支持进度、掌握度、高亮、答案揭晓、AI 摘要和问答。 | 部分完成 | [NotePage](../apps/web/studio/NotePage.vue) · 有本机学习状态和答案揭晓，缺完整学习进度、高亮、AI 摘要与问答。 |

### 生活与过渡

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q31 | ABCDEFGIJL | 生活区涵盖动态、照片、旅行、日记、动漫、电影、音乐、游戏、年度时间线和随想。 | 部分完成 | [LifeHub](../apps/web/studio/LifeHub.vue) · 有日常、相册、追番影视、游戏、音乐和足迹。日记、年度时间线和随想未完整独立落地。 |
| Q32 | DA | 兼用子分区和时间线。 | 原型达标 | [LifeHub](../apps/web/studio/LifeHub.vue) · 子分区与 LifeTimeline 时间线同时保留。 |
| Q33 | ACDG | 使用胶片、日落、夏日与季节视觉。 | 部分完成 | [LifeAlbum](../apps/web/studio/LifeAlbum.vue) · 有沿海、夏日插画和相册构图。胶片、日落及四季变化未完整实现。 |
| Q34 | 全部 | 动态支持文字、图片网格、视频、音乐、地点、天气、心情、Markdown、链接、评论、点赞、表情回应、私密、密码、定时和置顶。 | 部分完成 | [LifeTimeline](../apps/web/studio/LifeTimeline.vue) · 动态、图片、日期筛选与全文可用。富媒体、互动、访问权限、定时置顶未全接入。 |
| Q35 | ABCEH | 相册支持瀑布流、按日期整理、相册、画廊和幻灯片。 | 部分完成 | [LifeAlbum](../apps/web/studio/LifeAlbum.vue) · 有相册、画廊和幻灯片，当前为网格布局，缺瀑布流与照片日期整理。 |
| Q36 | ABCEFGHI | 管理动漫、电影和 Steam 游戏，支持评分、Bangumi 与 Steam 同步、手动录入和年度整理。 | 部分完成 | [LifeCollection](../apps/web/studio/LifeCollection.vue) · 有游戏接口及影视演示，影视尚未接入。Steam ID 字段不等于同步，缺双平台同步和年度整理。 |
| Q37 | CDEFGHIJKL | 导航提供音乐入口与独立音乐页，支持连续播放、歌词、唱片动画、网易云、本地音乐和自定义列表。首页默认隐藏播放器，访客主动点击才播放。 | 部分完成 | [LifeMusic](../apps/web/studio/LifeMusic.vue) · 音乐入口、主动播放、跨页保留播放器、旋转唱片已做。缺歌词、网易云和完整自定义歌单。入口为生活子页。 |
| Q38 | ADEF | 旅行地图支持中国地图、照片、城市及自定义内容。 | 部分完成 | [LifeTrips](../apps/web/studio/LifeTrips.vue) · 福建三城演示路线、图片和日记可见。缺全国地图和真实地点编辑保存。 |
| Q39 | BC | 共享导航、基础字体和组件规则，栏目独立配色、背景、展示字体、排版和动效。 | 部分完成 | [Studio](../apps/web/studio/Studio.vue) · 共享导航，栏目各有布局。按最新意见保持同一壁纸，独立字体、配色、动效配置未齐。 |
| Q40 | ABCD | 淡入淡出、背景交叉渐变、内容轻微上浮、封面放大为文章页头。 | 部分完成 | [Studio](../apps/web/studio/Studio.vue) · 已有内容淡入、横移与导航下划线。保留共享背景，未见封面放大到正文页头的连续过渡。 |

### 工作台与后台

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q41 | ABF | 后台参考 Linear、Apple 与个人化视觉。 | 待验收 | [Workbench](../apps/web/studio/Workbench.vue) · 已有简洁工作台，正式管理端整体视觉尚待对照与确认。 |
| Q42 | B | 后台采用可折叠双层侧边栏。 | 部分完成 | [Workbench](../apps/web/studio/Workbench.vue) · 侧栏可折叠，现为分组单栏，未实现完整双层联动。 |
| Q43 | 全部 | 仪表盘模块包含欢迎信息、统计、趋势、排行、评论、草稿、快速发布、热力图、服务器、AI 费用、可用时间与日历。 | 部分完成 | [OverviewDesk](../apps/web/studio/OverviewDesk.vue) · 有欢迎、公开内容统计、最近发布和日历。缺排行、评论、服务器、费用、可用时间等。 |
| Q44 | BCD | 支持实时编辑和拖拽布局。 | 部分完成 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 有实时预览，缺拖拽编排。 |
| Q45 | 全部 | 支持预览、草稿、撤销、回滚、导入导出、预设、日间设置、移动端设置、节日设置、自定义 CSS、重置和对比。 | 部分完成 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 有本机草稿、撤销、上一版、导入导出、预设、深浅、移动、重置和对比。缺节日、CSS、服务端版本发布。 |
| Q46 | 全部 | 素材支持上传、URL、文件夹、标签、压缩、缩略图、裁切、移动端素材、文字、特效、音乐、视频、定时、CDN、引用与许可记录。 | 部分完成 | [MediaView](../apps/admin/src/views/MediaView.vue) · 原后台有上传预览，工作台可选本机图。文件夹、标签、衍生图、授权、引用、定时和 CDN 管理未齐。 |
| Q47 | ABEF | 编辑器支持分栏、即时预览与源码模式。 | 部分完成 | [DraftDesk](../apps/web/studio/DraftDesk.vue) · Markdown 源码与实时分栏预览可用，缺独立模式切换及正式编辑器接入。 |
| Q48 | 全部 | 支持自动保存、粘贴、Word 和 Markdown、批量操作、片段、斜杠命令、大纲、专注、差异、定时、预览、模板、统计与引用。 | 部分完成 | [DraftDesk](../apps/web/studio/DraftDesk.vue) · 本机自动保存、Markdown 导入导出与预览已做。Word、批量、命令、模板、大纲、差异、引用等未齐。 |
| Q49 | 全部 | AI 支持摘要、标题、拼写、润色、选区、SEO、翻译、测验、检索、推荐、自定义提示词、提供商、密钥和差异视图。 | 未见实现 | [Workbench](../apps/web/studio/Workbench.vue) · 未见完整 AI 工作流、提供商设置、密钥管理与差异确认。 |

### 手机与交互

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q50 | DE | 手机首页隐藏底部导航，其他页面显示，向上滑动阅读时收起，向下滑动恢复。 | 原型达标 | [MobileNav](../apps/web/studio/MobileNav.vue) · 首页隐藏，内容页有底栏，滚动收起和恢复通过复测。 |
| Q51 | BCDEF | 移动端支持竖屏、独立裁切与减少动态效果。 | 原型达标 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 竖屏预览、移动双轴焦点和减弱动效已做。仍使用同一张源图。 |
| Q52 | ABCFH | 支持 PWA、应用图标、离线文章、评论提醒与滑动手势。 | 未见实现 | [main](../apps/web/studio/main.ts) · 未见 PWA 清单、离线文章缓存、评论提醒及配套手势流程。 |
| Q53 | BEGH | 首次访问可配置 Logo 渐显、背景由模糊变清晰，后续直接进入。 | 部分完成 | [Studio](../apps/web/studio/Studio.vue) · 有首次入场开关、标志和背景动画，缺分别设置 Logo 与过渡参数。 |
| Q54 | BCDEFG | 主题切换使用圆形日月及对应背景，支持跟随系统、按时段切换和手动覆盖。 | 原型达标 | [Studio](../apps/web/studio/Studio.vue) · 有圆形主题过渡、深色壁纸、系统与时段模式及手动覆盖。浏览器不支持过渡时直接切换。 |
| Q55 | I | 不使用陪伴角色，保留背景插画人物。 | 原型达标 | [Studio](../apps/web/studio/Studio.vue) · 采用后来更正的 I。无陪伴角色，插画人物保留。 |
| Q56 | AFGIKL | 返回顶部、阅读设置、目录、全屏，自动折叠、悬停展开，首页隐藏工具栏。 | 原型达标 | [ReadingTools](../apps/web/studio/ReadingTools.vue) · 阅读页支持目录、全屏、设置、回顶、悬停展开和折叠，首页隐藏。 |
| Q57 | BCDEFGHJ | 搜索采用 Spotlight 式界面，支持 Ctrl+K、内容搜索、历史、筛选、键盘操作、预览和高亮。 | 部分完成 | [SearchDesk](../apps/web/studio/SearchDesk.vue) · 快捷键、筛选、历史、预览、高亮和键盘操作已做。真实来源有分页上限，跨栏目全文命中未验全。 |
| Q58 | ABCDFHIJKL | 提供按压、下划线、缩放、浮起、渐显、图标反馈、导航动效、骨架屏、渐进呈现与操作反馈。 | 部分完成 | [studio](../apps/web/studio/studio.css) · 有悬停、按压、缩放、淡入、导航与操作反馈。骨架屏和渐进加载未全覆盖。 |
| Q59 | A | 无交互声音或自动环境音，独立音乐播放器由访客主动开启。 | 原型达标 | [LifeMusic](../apps/web/studio/LifeMusic.vue) · 依更正保留静音交互，音乐需主动播放，首页默认隐藏播放控件。 |
| Q60 | DAEB | 整体体验体现个人世界、审美、平静和辨识度。 | 待验收 | [Studio](../apps/web/studio/Studio.vue) · 整体安静度、个人感与辨识度需本人确认。 |

### 视觉与配置

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q61 | 全部 | 审查紫蓝渐变、卡片堆叠、假玻璃、过度规整、标题图标、英文装饰、胶囊徽章、同质字体、光球、弹跳、空话、SaaS 构图、过多边框、Emoji 和无用统计。 | 待验收 | [panorama](../apps/web/studio/panorama.css) · 已减少卡片、玻璃和装饰，未完成全站逐页视觉审查。 |
| Q62 | E | 圆角按组件定义。 | 原型达标 | [panorama](../apps/web/studio/panorama.css) · 菜单、图片、对话框和头像使用不同圆角规则。 |
| Q63 | FG | 材质按页面选择，并支持自适应。 | 部分完成 | [panorama](../apps/web/studio/panorama.css) · 有栏目材质及部分对比度适配，缺完整背景自适应。 |
| Q64 | DE | 布局密度可调整。 | 部分完成 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 首页三档间距，阅读可调行距。其他栏目尚无统一密度配置。 |
| Q65 | CDFH | 支持提取配色、逐页配置及对比度控制。 | 部分完成 | [theme](../apps/web/studio/theme.ts) · 有遮罩、深浅色和焦点。缺背景取色、逐页配色、自动对比度校正。 |
| Q66 | ABDEFG | 保留全幅背景、居中头像、简介、社交入口、导航与粒子。 | 原型达标 | [WelcomePage](../apps/web/studio/WelcomePage.vue) · 全幅插画、居中头像、简介、链接、导航与粒子保留，首页不混入栏目内容。 |
| Q67 | BDEFH | 头像区域支持边框、悬停、关于页入口、彩蛋及隐藏。 | 原型达标 | [WelcomePage](../apps/web/studio/WelcomePage.vue) · 头像显隐、边框、悬停星光、关于弹窗与关于页入口可用。 |
| Q68 | E | 昵称与自我介绍由后台配置，支持分行、字体与强调，默认极简署名。 | 原型达标 | [ThemeDesk](../apps/web/studio/ThemeDesk.vue) · 昵称、简介、换行、字体和重点标记已支持。配置仅限本机。 |
| Q69 | AEFGH | 社交入口支持图标、悬停、二维码、SVG、排序和链接目标设置。 | 部分完成 | [WelcomePage](../apps/web/studio/WelcomePage.vue) · 支持内置 SVG、悬停名称、排序和打开方式，缺二维码与自定义 SVG 导入。 |
| Q70 | AF | 首页默认单屏，后台可开启第二屏。小屏与放大文字允许滚动。 | 部分完成 | [panorama](../apps/web/studio/panorama.css) · 默认单屏，长文本可换行。未提供可选第二屏，极端文字放大需回归。 |

### 栏目与交付

| 题号 | 选项 | 访谈要求 | 状态 | 证据与剩余项 |
|---|---|---|---|---|
| Q71 | ABCDEFMN | 导航涵盖首页、文章、笔记、生活、项目、关于和更多，支持配置。 | 原型达标 | [Studio](../apps/web/studio/Studio.vue) · 七个入口齐备，中间五项可排序，手机底栏同步。首页与更多固定。 |
| Q72 | ABCDEFGHIJ | 项目支持 GitHub 来源和手动录入，展示截图、视频、技术栈、架构图、时间线、相关文章、统计、状态与详情。 | 部分完成 | [StudioDirectory](../apps/web/studio/StudioDirectory.vue) · 可看项目、详情、源码和演示链接，缺 GitHub 自动导入及完整架构、视频、统计和关联文章。 |
| Q73 | ABCDFGIJKM | 关于页涵盖个人资料、爱好、技能、时间线、设备、兴趣、联系方式、照片、历史与自定义内容。 | 部分完成 | [StudioDirectory](../apps/web/studio/StudioDirectory.vue) · 有个人资料与介绍，设备、时间线、照片、历史及自定义内容区未齐。 |
| Q74 | ABCDEFHIJKL | 友链支持分类、健康状态、申请和预览，并提供留言墙、留言、回复、邮件、OAuth 与审核。 | 部分完成 | [CommunityDesk](../apps/web/studio/CommunityDesk.vue) · 友链、申请和回复为页面演示，离开即清空。缺持久化、健康检查、审核、邮件和 OAuth。 |
| Q75 | ABCDGH | 彩蛋支持头像、日期、生日、午夜、空闲、壁纸及自定义触发。 | 部分完成 | [Studio](../apps/web/studio/Studio.vue) · 已有头像、空闲与壁纸互动。缺生日、日期、午夜和触发规则编辑。 |
| Q76 | CDEF | 根据设备及性能自适应。 | 部分完成 | [Studio](../apps/web/studio/Studio.vue) · 有窄屏适配与减弱动效。未见按帧率、设备能力动态降级的完整策略。 |
| Q77 | BCDEFG | 使用授权素材或用户提供的图片，缺图时标注占位并列出尺寸和构图要求，后台可更换。禁止主动生成 AI 图片。 | 部分完成 | [VISUAL_M1](../docs/VISUAL_M1.md) · 当前沿用早期临时图，工作台可替换。缺正式授权素材、逐图许可与横竖屏构图清单。 |
| Q78 | CD | 在 D 基础上系统性重绘，主要栏目各提供两套可运行原型。 | 已改口 | [VISUAL_M1](../docs/VISUAL_M1.md) · 后续已决定合并为一个入口，保留海湾首页构图和窗边栏目布局，不再维护两套平行版本。 |
| Q79 | ABE | 按 V1–11 顺序，先访客视觉原型，再分批接入业务。 | 部分完成 | [PROGRESS](../docs/PROGRESS.md) · 已推进至 V10 部分内容，V11 全量回归和分批业务接入尚未收尾。 |
| Q80 | DEFG | Coordinator 自主协调并组织 Worker 执行，替换现有方案前需审批。 | 部分完成 | [PROGRESS](../docs/PROGRESS.md) · 有协作与交接记录，正式前端尚未替换。历史全部调度细节未逐项复核。 |
| Q81 | A | 确认设计共识，写入项目文档并开始第一里程碑，正式替换仍待单独确认。 | 已确认 | [VISUAL_M1](../docs/VISUAL_M1.md) · 已确认启动原型阶段，未授权全面替换。 |

## 本轮复测与边界

本机 5196 的 /d 可访问，8080 的 /api/public/articles 连接失败，curl 返回 000。默认模式使用演示内容。未重新验证线上曲库、正式后台写入、跨设备持久化、真实数据库、实体手机或全站视觉对比度。未改应用代码。

以下命令通过，脚本位于本机 .local，未纳入 Git。Chrome 由自动化脚本启动。表内其余项目主要依据代码与历史记录。

| 命令 | 观察结果 |
|---|---|
| `node .local/v9.cjs` | 360、390、701、980、1366 宽度的搜索、阅读、笔记、生活与适用宽度的底栏或全屏流程通过。 |
| `node .local/disctest.cjs` | 390、1280 宽度播放本地演示音频，核对唱片实际角度变化、暂停、恢复、手动开关及减弱动效。 |
| `node .local/links.cjs` | 社交链接校验、排序、预览、头像与关于弹窗、四宽度菜单边界及移动跳转通过。 |
| `node .local/stars.cjs` | 两种宽度检查星尘、背景粒子、连点上限、清理与减弱动效。 |
| `node .local/signature.cjs` | 署名、预览、手机焦点、旧配置读取和长文本边界通过。 |
| `node .local/audit-polish.cjs` | 旧测试副本将涟漪选择器更新为星尘。390、1280 宽度验证双击、日贡献、键盘与触控、进度环及回顶。 |
