# 首页设计评审 · 2026-12-19
基于 13f3c56。VISUAL_REDESIGN_MASTER_PROMPT 覆盖 DESIGN 的紫色、玻璃、Bento 和强制全屏选择。保留中文、可访问性、Markdown 与真实业务边界。审批前不改 DESIGN、生产入口和 V5。

## Chrome 观察
本机 .local/visual 下 old0 访客、old1 登录、ref0–2 参考站、nav0–2 交互。后缀 1440/390 为宽度，s 滚动、d 系统深色重载。第三方画面只在本地研究。
- 旧站桌面右上多个胶囊挤在一排，手机只剩山和屋顶，标题遮住下方细节。新稿把设置收起，重点检查车头、人物和主标题互不重叠。旧版滚动后分类、归档、状态与后台表单都靠淡紫内外框分组。新稿以缩进、行距和直线组织阅读。
- 50% https://mizuki.mysqil.com/ 横幅波浪接左右栏，标题文字逐步出现，导航 Links 浮层就地展开，手机换竖图和单列。系统深色重载内容仍浅。取人物与文章同时入场，舍右栏和多排标签。
- 30% https://innei.in/ 小头像、动态短语、大片空白，滚动后分栏细时间线，手机抽屉从底部展开，深色保留强调色。取疏密转折，把近作提前。
- 20% https://fuwari.vercel.app/posts/expressive-code/ 实读代码示例。上方主题色滑杆和窄屏菜单按需显示。正文压住横幅下缘，元信息一行，深底代码与小节交替，手机撤侧栏。取正文行长、独立代码面，减少外框。

## 构图与素材
A 列车横幅让出下半屏，头像跨接侧栏和文章。B 用作者自述与书桌对开，按编号检索。C 让自行车位于右侧三分线，竖屏以车手为焦点，翻过封面进入当期手记。浅色纸面、暗色墨面；正文系统字体，标题宋体，短动效支持减少动态。
内置 image_gen 由本轮 Coordinator 提示生成，项目自用，按生成服务输出条款使用，无第三方参考图。原图 apps/web/studio/ 依次为 train.png、desk.png、hill.png。标识为原创海鸟与浪。提示词如下。

Ultra wide 16:9 full bleed high resolution Japanese anime background painting, hand-painted gouache textures and precise delicate ink lines, breathtaking nuanced color, editorial artbook quality, no typography or watermark. A breezy coastal railway crossing on a brilliant summer noon, turquoise sea with glitter and distant islands on left, pale green and cream single electric train entering from right, power lines and a striped crossing pole, small coral flowers. Compose ALL focal details in central horizontal band at y=50% for panoramic crop.

Ultra wide 16:9 full bleed high resolution Japanese anime background painting, hand-painted gouache textures and precise delicate ink lines, breathtaking nuanced color, editorial artbook quality, no typography or watermark. A quiet intimate closeup of a lived-in wooden desk beside an open window overlooking the sea, notebook with sketches, headphones, amber iced coffee, potted leaves, sunlight and dappled shadows, sage mint curtains blowing, amber and cream palette.

Ultra wide 16:9 full bleed high resolution Japanese anime background painting, hand-painted gouache textures and precise delicate ink lines, breathtaking nuanced color, editorial artbook quality, no typography or watermark. An unforgettable cinematic panoramic view down a steep Japanese street to a sparkling bay in late afternoon, a solitary young adult woman short black hair white shirt long navy skirt with a bicycle seen from behind at x=64% y=67%, orange railway mirror, delicate overhead cables, distant ferry, luminous towering ivory cumulus clouds on right, deep cerulean sky clear on upper left, deep indigo foreground shadows, tiny orange highlights.

## 评审
[深浅色对照](evidence/visual/index.html)。首选 A，第一屏保留完整车头、作者和首篇摘要。B 适合长目录，生活内容靠后。C 竖屏保留车手，阅读多一次下滑。图为临时素材，A 横幅建议约 4:1，保留中央水平带，B 约 3:2，C 横幅 16:9 与竖屏 9:19，焦点横向 65%。个人头像、相册照片与文章封面待提供。当前仅文章可切换真实源，演示资料在 edition.ts，文章在 posts.ts。

## D 沿海手记
沿用 C 海岸图和简短署名。左侧资料，中间文章图文、笔记日期索引、生活时间线互斥切换，右侧按当前栏目标记日期，复用 Pinia 播放器。手机菜单直达日历和音乐。演示音频 coast.wav 为本轮合成的 29 秒短曲。待替换头像、首图、简介、封面和音乐。真实模式仅按首批公开文章分类名笔记、生活划分，其余归文章，正式内容模型与其他页面待定。

## D 第二轮排版
参考 https://innei.in/ 首屏的中轴、头像、自述、留白和轻导航，实测图 .local/visual/recheck*。首页仅保留身份和入口。原全屏画面由去看海打开，栏目页沿用两侧栏，动效后置。截图 docs/evidence/visual/home1440light.jpg 与 home390light.jpg。

## D 原型 · 文章与海风动效
文章栏目移除个人资料，悬停文章可按分栏浏览标题，列表展示封面、标题与摘要。首页延续头像的海青和暖金，海鸟与潮线保持静止，粒子在两侧缓慢移动。手机中段避开昵称和链接。风形按钮记住动效偏好，系统减少动态效果优先。截图见 docs/evidence/visual/breeze*.jpg 与 v61440*.jpg。

## D 透明首页
复用 hill.png 全屏铺底，导航、自述与页脚直接叠在海景上。去看海显示无遮挡原图。分栏菜单保留深色底。五档宽度自动化检查通过，按用户要求停用 Computer Use。

## D 首页自定义链接
移除去看海和原图弹窗。页脚可编辑 GitHub 旁的一个可选链接，支持站内路径和 HTTP(S)。仅在当前浏览器的原型地址下保存。五档宽度测试通过。

## M1 · 海湾与窗边
[五轮决策](VISUAL_INTERVIEW.md) 与 [第一里程碑](VISUAL_M1.md) 以 2026-12-20 确认为准。V01–07 为早期沿革。新稿移除页脚、演示徽章与固定飞鸟潮线，保留 D 的自定义链接数据。

## M1 V3–4 · 文章与阅读
海湾以列车横幅延伸到横排文章，阅读页标题叠在封面上。窗边采用纸色底、对开页头、双列画廊。初稿书桌图紧接同图首篇，已换页头。窄屏将系列移至正文后，目录收起。对照见 evidence/visual/m1 下 bay 和 window 的 list、read 及 Dark 截图。

## M1 V5 · 笔记书架与知识库
海湾以横幅和三本立式书封组织入口，缩短横幅后在 1440×850 可见全部四个标题。窗边以左侧书房图和右侧索引组织。海湾桌面阅读使用左目录、正文、右侧知识图，窗边把笔记本移到正文上方。手机折叠目录，知识关系移到正文后。旧图仅用作预览。

## M1 V6 · 生活与收藏空间
海湾版以日期列、细线与圆点串起日常，右侧保留日历，小屏改为首条动态上方展开。窗边版以书桌、月份索引与留白相纸组织时间线。独立相册、追番影视、游戏、音乐、足迹共用分栏导航。截图见 evidence/visual/m1 下 life 系列。沿用旧预览图与 coast.wav。

## M1 V6 · 栏目切换
跨栏目时保留上一帧，等待新页面挂载和首张非懒加载图片解码，最多等待 500 毫秒。使用 480 毫秒的渐变遮罩由上向下揭开新页。同栏目筛选、关闭动效或不支持 View Transitions 时直接更新。

## M1 V6 · 共享壁纸
进入栏目时保留原壁纸及光影，首页署名淡出，阅读区在其上出现。返回首页沿用同一背景节点。保持导航布局一致，桌面滚动条出现时背景和站标位置不变。
