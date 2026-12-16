import type { Messages } from '../schema'

export const jaJP: Messages = {
  app: {
    name: '個人ブログ管理画面',
    shortName: '管理画面',
    siteName: '個人ブログ',
  },
  layout: {
    currentUser: 'ログイン中のユーザー：{username}',
  },
  meta: {
    login: '管理者ログイン',
    dashboard: 'ワークベンチ',
    notFound: 'ページが見つかりません',
  },
  common: {
    skipToMain: 'メインコンテンツへ移動',
    loading: '読み込み中…',
    retry: '再試行',
    retrying: '再試行中…',
    logout: 'ログアウト',
    loggingOut: 'ログアウト中…',
    requestId: 'リクエスト番号',
    errorCode: 'エラーコード',
  },
  theme: {
    triggerLabel: '外観：{mode}',
    menuLabel: '外観モード',
    modes: {
      system: 'システムに従う',
      light: 'ライト',
      dark: 'ダーク',
    },
  },
  login: {
    eyebrow: '管理者入口',
    title: '管理者ログイン',
    subtitle: '管理者アカウントでログインして、個人ブログのコンテンツを管理します。',
    username: {
      label: 'ユーザー名',
      placeholder: '管理者のユーザー名を入力してください',
      required: 'ユーザー名を入力してください',
      max: 'ユーザー名は 64 文字以内で入力してください',
    },
    password: {
      label: 'パスワード',
      placeholder: 'パスワードを入力してください',
      required: 'パスワードを入力してください',
      show: 'パスワードを表示',
      hide: 'パスワードを隠す',
    },
    submit: 'ログイン',
    submitting: 'ログイン中…',
    retry: 'ログインを再試行',
    errorTitle: 'ログインに失敗しました',
    verifyFailed: 'ログインに成功しましたが、本人確認に失敗しました。もう一度ログインしてください。',
    memoryHint:
      '安全のため、ログイン情報はこのページのメモリ内にのみ保持されます。ページを再読み込みまたは閉じると、再度ログインが必要です。',
    footer: '許可された管理者のみ利用できます。',
    notices: {
      required: 'ワークベンチを開く前に管理者アカウントでログインしてください。',
      expired: 'ログイン状態の有効期限が切れました。もう一度ログインしてください。',
      loggedOut: '安全にログアウトしました。',
    },
  },
  dashboard: {
    title: 'ワークベンチ',
    subtitle: '現在の管理者情報とログインセッションの状態を確認します。',
    account: {
      title: '現在の管理者',
      description: '以下の情報は、サーバーの本人確認 API の実際のレスポンスに基づいています。',
      username: 'ユーザー名',
      role: '権限',
      roleAdmin: '管理者（ADMIN）',
      roleUnknown: '不明な権限',
      verified: '確認済み',
      expiresAt: '認証情報の有効期限',
      expiresHint: '期限切れ後は再ログインが必要です',
      signedInAt: 'このページでのログイン時刻',
      tokenStorage: '認証情報の保存先',
      tokenStorageValue: 'このページのメモリ内のみ（ローカルストレージには保存しません）',
    },
    refresh: '本人確認を再実行',
    refreshing: '確認中…',
    verifySuccess: '本人確認に成功しました（{time}）。',
    verifyError: {
      title: 'ログイン状態を確認できません',
      description:
        'サーバーで現在のログイン情報を確認できませんでした。ネットワークまたはバックエンドサービスを確認して再試行するか、ログアウトしてから再度ログインしてください。',
    },
    refreshError: {
      title: '本人確認に失敗しました',
      description: '今回の再確認は成功しませんでした。以下には前回確認済みのセッション情報を表示しています。再試行してください。',
    },
    logoutError: {
      title: 'ログアウトに失敗しました',
      description:
        'サーバーにセッションの取り消しを通知できませんでした。このページではログイン状態が維持されています。ログアウトを再試行してください。',
    },
    session: {
      title: 'セッションとセキュリティ',
      description: '認証情報はリクエストごとに Bearer トークンとして送信され、このページのメモリ内にのみ保持されます。',
      pointMemory: 'ページを再読み込みまたは閉じると、再度ログインが必要です。',
      pointRevoke: 'ログアウトすると、このアカウントのすべてのセッションが直ちに無効になります。',
    },
    upcoming: {
      title: '機能モジュール',
      description:
        'コンテンツ管理、メディアライブラリ、コメント・ゲストブックの承認、サイト設定などのモジュールは今後のフェーズで追加されます。現在は実際の API から取得したセッション情報のみを表示し、ダミーデータは含まれていません。',
    },
  },
  notFound: {
    title: 'ページが見つかりません',
    description: 'お探しのページは存在しないか、移動されました。URL を確認して再度お試しください。',
    backDashboard: 'ワークベンチへ戻る',
    goLogin: 'ログイン画面へ',
  },
  roles: {
    ADMIN: '管理者',
  },
  errors: {
    invalidCredentials: 'ユーザー名またはパスワードが正しくありません。確認して再試行してください。',
    unauthorized: 'ログイン状態の有効期限が切れました。もう一度ログインしてください。',
    validation: '入力内容が正しくありません。確認して再試行してください。',
    rateLimited: '操作が多すぎます。しばらくしてから再試行してください。',
    forbidden: 'このアカウントにはこの操作を行う権限がありません。',
    network: 'サーバーに接続できません。ネットワークまたはバックエンドサービスの起動を確認して再試行してください。',
    timeout: 'リクエストがタイムアウトしました。ネットワークを確認して再試行してください。',
    internal: 'サーバーでリクエストを処理できませんでした。しばらくしてから再試行してください。',
    invalidResponse: 'サーバーから認識できない応答が返されました。しばらくしてから再試行してください。',
    unknown: '予期しないエラーが発生しました。しばらくしてから再試行してください。',
  },
}
