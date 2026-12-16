import type { MessageKey } from './zh-CN';

const ja: Record<MessageKey, string> = {
  'meta.title': 'パーソナルブログ',
  'meta.titleHome': 'パーソナルブログ · ゆっくり書いて、丁寧に暮らす',
  'meta.titleNotFound': 'ページが見つかりません · パーソナルブログ',

  'a11y.skipToContent': 'メインコンテンツへ移動',
  'a11y.brandHome': 'パーソナルブログ、ホームへ戻る',

  'brand.name': 'パーソナルブログ',

  'controls.theme.legend': 'テーマ',
  'controls.theme.light': 'ライト',
  'controls.theme.dark': 'ダーク',
  'controls.theme.system': 'システム',
  'controls.motion.label': 'モーション',
  'controls.motion.hint': '既定ではシステム設定に従い、いつでも切り替えられます',

  'hero.title': 'ゆっくり書いて、丁寧に暮らす。',
  'hero.lead':
    '技術記事や個人プロジェクト、音楽やゲーム、アルバム、そして日常の小さな風景をここに少しずつ集めていきます。よければ、ときどき覗いてみてください。',

  'status.heading': 'サイトの状態',
  'status.checkingTitle': 'サイトの状態を確認しています…',
  'status.checkingDescription': 'ページとコンテンツサービスが利用できるか確認しています。',
  'status.upTitle': 'サイトは正常に動作しています',
  'status.upDescription': 'ページとコンテンツサービスは利用可能です。',
  'status.downTitle': 'サイトは一時的に利用できません',
  'status.downDescription': 'サービスは復旧中です。しばらくしてから再試行してください。',
  'status.errorTitle': 'サイトの状態を確認できません',
  'status.errorTimeout': 'リクエストがタイムアウトしました。しばらくしてから再試行してください。',
  'status.errorNetwork':
    '現在サイトのサービスに接続できません。しばらくしてから再試行してください。',
  'status.errorUnexpected':
    'サイトから認識できない応答が返されました。しばらくしてから再試行してください。',
  'status.errorHttp':
    'サイトのサービスが一時的に異常です（HTTP {status}）。しばらくしてから再試行してください。',
  'status.retry': '再試行',
  'status.refresh': '再確認',
  'status.retryHint': '再試行しても失敗する場合は、「技術情報」でエラー内容を確認してください。',
  'status.details.title': '技術情報',
  'status.details.endpoint': 'エンドポイント',
  'status.details.endpointValue': 'GET /api/v1/health',
  'status.details.checkedAt': '確認時刻',
  'status.details.latency': '応答時間',
  'status.details.httpStatus': 'HTTP ステータス',
  'status.details.serviceStatus': 'サービス状態',
  'status.details.errorCode': 'エラーコード',
  'status.details.requestId': 'リクエスト ID',
  'status.details.message': 'メッセージ',
  'status.latencyValue': '{ms} ミリ秒',

  'footer.rights': '© {year} パーソナルブログ',

  'notFound.eyebrow': '404',
  'notFound.title': 'このページはまだ書かれていません',
  'notFound.description': 'アクセスしたアドレスは存在しないか、移動された可能性があります。',
  'notFound.backHome': 'ホームへ戻る',
  'notFound.viewStatus': 'サイトの状態を見る',
};

export default ja;
