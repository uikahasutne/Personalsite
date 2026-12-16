import type { MessageKey } from './zh-CN';

const ja: Record<MessageKey, string> = {
  'meta.title': 'パーソナルブログ',
  'meta.titleHome': 'パーソナルブログ · サイト入口',
  'meta.titleNotFound': 'ページが見つかりません · パーソナルブログ',
  'meta.description': 'パーソナルブログの入口：テーマとモーション設定、実際のサービス状態。',

  'a11y.skipToContent': 'メインコンテンツへ移動',
  'a11y.brandHome': 'パーソナルブログ、ホームへ戻る',

  'brand.name': 'パーソナルブログ',
  'brand.note': 'サイト入口',

  'controls.theme.legend': 'テーマ',
  'controls.theme.light': 'ライト',
  'controls.theme.dark': 'ダーク',
  'controls.theme.system': 'システム',
  'controls.motion.label': 'モーション',
  'controls.motion.hint': '既定ではシステム設定に従い、いつでも切り替えられます',

  'hero.eyebrow': 'サイト入口 · 構築中',
  'hero.title': 'ゆっくり書いて、丁寧に暮らす。',
  'hero.lead':
    '技術記事や個人プロジェクト、そして音楽・ゲーム・アルバムといった日常の小さな風景、ふと言葉にしたくなることをここに集めます。現在は入口を構築中で、外観設定と実際のサービス状態を先に公開しています。',
  'hero.primaryCta': 'サービス状態を見る',
  'hero.secondaryCta': '現在の段階を知る',
  'hero.preferenceHint':
    'テーマとモーションはヘッダーからいつでも変更でき、選択はこのブラウザーにのみ保存されます。',

  'status.eyebrow': 'ヘルスチェック',
  'status.heading': 'サービス状態',
  'status.description':
    '/api/v1/health を直接読み込み、サービスとデータベースの実際の応答を表示します。失敗時はすぐに再試行できます。',
  'status.endpointLabel': 'エンドポイント',
  'status.endpoint': 'GET /api/v1/health',
  'status.tagChecking': '確認中',
  'status.tagUp': '正常',
  'status.tagDown': '利用不可',
  'status.tagError': '異常',
  'status.checkingTitle': 'サービス状態を確認しています…',
  'status.checkingDescription': 'バックエンドのヘルスチェックを要求しています。',
  'status.upTitle': 'サービスは正常です',
  'status.upDescription': 'ヘルスチェックは 200 を返し、ステータスは UP です。',
  'status.downTitle': 'サービスは一時的に利用できません',
  'status.downDescription':
    'ヘルスチェックは 503 を返しました。バックエンドは現在リクエストを処理できません。',
  'status.errorTitle': 'サービス状態を取得できません',
  'status.errorTimeout': 'リクエストがタイムアウトしました。ローカルのバックエンドが起動しているか確認してください。',
  'status.errorNetwork':
    'サービスに接続できません。ローカルのバックエンドが起動し、/api がプロキシされているか確認してください。',
  'status.errorUnexpected': 'サービスの応答がヘルスチェックの契約と一致しません。',
  'status.errorHttp': '想定外の HTTP ステータス（{status}）が返されました。',
  'status.retry': '再試行',
  'status.refresh': '再確認',
  'status.retryHint':
    'しばらくしてから再試行できます。問題が続く場合は、エラーコードとリクエスト ID を管理者に伝えてください。',
  'status.detail.checkedAt': '確認時刻',
  'status.detail.latency': '応答時間',
  'status.detail.httpStatus': 'HTTP ステータス',
  'status.detail.serviceStatus': 'サービス状態',
  'status.detail.errorCode': 'エラーコード',
  'status.detail.requestId': 'リクエスト ID',
  'status.detail.message': 'メッセージ',
  'status.latencyValue': '{ms} ミリ秒',

  'current.eyebrow': '現在の段階',
  'current.heading': '今できること',
  'current.description':
    '実際に利用できる機能だけを表示します。未公開のセクションにはクリック可能な入口を置きません。',
  'current.openTitle': '公開中',
  'current.openBadge': '利用可',
  'current.featureThemeTitle': 'テーマ設定',
  'current.featureThemeDescription':
    'ライト、ダーク、システム追従から選択でき、設定はこのブラウザーに保存されます。',
  'current.featureMotionTitle': 'モーション設定',
  'current.featureMotionDescription':
    'いつでもオン・オフを切り替えられます。未選択の間はシステムの視差効果を減らす設定に従います。',
  'current.featureHealthTitle': 'サービス状態',
  'current.featureHealthDescription':
    '実際のヘルスチェック API を読み込み、失敗時は理由を表示して再試行できます。',
  'current.upcomingTitle': 'コンテンツ予定',
  'current.upcomingBadge': '公開予定',
  'current.upcomingDescription':
    '記事、カテゴリとタグ、アーカイブ、つぶやき、音楽、ゲーム、アルバム、プロジェクト、相互リンク、ゲストブックは今後の段階で順次公開します。',
  'current.upcomingNote':
    '公開前は入口を設けず、空のページやリンク切れを避けています。',
  'current.upcomingArticles': '記事',
  'current.upcomingTaxonomy': 'カテゴリとタグ',
  'current.upcomingArchive': 'アーカイブ',
  'current.upcomingMoments': 'つぶやき',
  'current.upcomingMusic': '音楽',
  'current.upcomingGames': 'ゲーム',
  'current.upcomingGallery': 'アルバム',
  'current.upcomingProjects': 'プロジェクト',
  'current.upcomingLinks': '相互リンク',
  'current.upcomingGuestbook': 'ゲストブック',

  'footer.note': 'ローカル開発段階 · 実際に利用できる機能のみ表示',
  'footer.rights': '© {year} パーソナルブログ',
  'footer.preferences': 'テーマとモーションの設定はこのブラウザーにのみ保存されます。',

  'notFound.eyebrow': '404',
  'notFound.title': 'このページはまだ書かれていません',
  'notFound.description': 'アクセスしたアドレスは存在しないか、ページはまだ公開されていません。',
  'notFound.backHome': 'ホームへ戻る',
  'notFound.viewStatus': 'サービス状態を見る',
};

export default ja;
