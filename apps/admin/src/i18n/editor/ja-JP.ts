import type { EditorMessages } from './zh-CN'

export const jaJP: EditorMessages = {
  'workbench.label': 'Markdown エディター',
  'workbench.modeLabel': '編集とプレビューの切り替え',
  'workbench.modeEdit': '編集',
  'workbench.modePreview': 'プレビュー',
  'workbench.sourceLabel': 'Markdown 本文',
  'workbench.previewLabel': 'ライブプレビュー',
  'workbench.previewPlaceholder':
    '編集エリアに Markdown を入力すると、ここに安全に描画されたプレビューが表示されます。',
  'workbench.placeholder': 'ここに Markdown 本文を入力…',
  'workbench.hint':
    'Markdown 記法とツールバーの書式設定に対応しています。有効な下書きは自動保存され、プレビューは公開画面と同じ安全なレンダラーを使用します。',
  'workbench.charCount': '{count} 文字',
  'workbench.transferLabel': 'Markdown のインポートとエクスポート',
  'workbench.toolbarLabel': 'Markdown 書式ツールバー',

  'toolbar.bold': '太字',
  'toolbar.italic': '斜体',
  'toolbar.heading': '見出し',
  'toolbar.quote': '引用',
  'toolbar.inlineCode': 'インラインコード',
  'toolbar.codeBlock': 'コードブロック',
  'toolbar.link': 'リンクを挿入',
  'toolbar.ul': '箇条書き',
  'toolbar.ol': '番号付きリスト',
  'toolbar.task': 'タスクリスト',
  'toolbar.rule': '区切り線',
  'toolbar.table': '表を挿入',
  'toolbar.uploadImage': '画像をアップロード',
  'toolbar.linkText': 'リンクテキスト',
  'toolbar.tableCol1': '列 1',
  'toolbar.tableCol2': '列 2',

  'transfer.import': 'Markdown をインポート',
  'transfer.export': 'Markdown をエクスポート',
  'transfer.importing': 'Markdown ファイルを読み込んでいます…',
  'transfer.confirmTitle': '本文を置き換え',
  'transfer.confirmMessage':
    'インポートすると現在の本文（{count} 文字）がファイルの内容に置き換わります。続けますか？',
  'transfer.confirm': '本文を置き換える',
  'transfer.cancel': 'キャンセル',
  'transfer.importSuccess': 'Markdown をインポートしました（{count} 文字）。',
  'transfer.importTooLarge':
    'インポートしたファイルは 500000 文字の上限を超えています。現在の本文は変更されていません。',
  'transfer.importEncoding':
    '選択したファイルは有効な UTF-8 テキストではありません。現在の本文は変更されていません。',
  'transfer.imageFailed': '画像を読み込めません。ローカルサービスと Typora または BLOG_IMAGE_ROOTS を確認してください。PNG・JPEG・静止 WebP は 8 MB までです。',
  'transfer.importReadFailed':
    '選択したファイルを読み込めませんでした。もう一度ファイルを選択して再試行してください。',
  'transfer.importFailedTitle': 'インポート失敗',
  'transfer.importRetry': 'ファイルを選び直す',
  'transfer.exportSuccess': 'Markdown ファイルをエクスポートしました。',
  'transfer.exportFailed': 'Markdown のエクスポートに失敗しました。もう一度お試しください。',
  'transfer.filenameFallback': 'article',

  'autosave.regionLabel': '下書きの自動保存状態',
  'autosave.pending': '変更あり、自動保存を待機中…',
  'autosave.saving': '自動保存中…',
  'autosave.savedAt': '自動保存済み · {time}',
  'autosave.unsaved': '未保存の変更があります',
  'autosave.pausedInvalid': '自動保存を一時停止中：有効なタイトルとスラッグを入力してください。',
  'autosave.disabledPublished':
    '公開済み記事の変更は自動保存されません。手動で保存してください。',
  'autosave.failedTitle': '自動保存に失敗しました',
  'autosave.failedDescription':
    '編集内容はページに残っています。ネットワークを確認するか、後で再試行してください。',
  'autosave.retry': '自動保存を再試行',

  'meta.newHint':
    '新しい記事はタイトルとスラッグが有効になると下書きとして自動保存されます。そのまま公開することもできます。',
  'meta.draftHint': '下書きは管理画面にのみ表示されます。有効な下書きの変更は自動保存されます。',
  'meta.publishedHint':
    '記事は公開されており公開ページから閲覧できます。変更は自動保存されず、取り下げると即座に公開ページから非表示になります。',

  'image.dialogTitle': '画像をアップロードして挿入',
  'image.chooseFile': '画像を選択',
  'image.fileHint':
    'PNG・JPEG に対応。1 枚最大 8 MiB、各辺 8192 ピクセル以内、合計 2000 万ピクセル以内です。',
  'image.visibilityNotice':
    'アップロードした画像は直ちに公開リンクで閲覧可能になります。リンクを知っている人は誰でも閲覧できるため、機密情報はアップロードしないでください。',
  'image.altLabel': '代替テキスト（alt）',
  'image.altPlaceholder': '画像の内容を簡潔に説明（任意）',
  'image.selectedFile': '{name} · {size}',
  'image.previewAlt': 'アップロード予定の画像プレビュー',
  'image.removeFile': '選択した画像を削除',
  'image.upload': 'アップロードして挿入',
  'image.uploading': 'アップロード中…',
  'image.cancel': 'キャンセル',
  'image.noFile': '先にアップロードする画像を選択してください。',
  'image.invalidType': 'PNG または JPEG 形式の画像のみ対応しています。',
  'image.tooLarge': '画像サイズが 8 MiB の上限を超えています。',
  'image.inserted': '画像をアップロードして本文に挿入しました。',
  'image.uploadFailedTitle': '画像のアップロードに失敗しました',
  'image.uploadFailedDescription':
    '選択した画像はダイアログに残っています。メッセージを確認して再試行してください。',
  'image.retry': 'アップロードを再試行',
  'image.errors.invalidImage':
    '画像が無効か、各辺 8192 ピクセル・合計 2000 万ピクセルの制限を超えています。',
  'image.errors.fileTooLarge': '画像サイズが 8 MiB の上限を超えています。',
  'image.errors.validation':
    'アップロード要求が不正です。PNG または JPEG 画像を 1 枚だけ選択してください。',
  'image.errors.rateLimited': 'アップロードが多すぎます。しばらくしてから再試行してください。',
  'image.errors.forbidden': 'このアカウントには画像をアップロードする権限がありません。',
  'image.errors.unauthorized': 'ログイン状態が無効になりました。もう一度ログインしてください。',
  'image.errors.network': 'サーバーに接続できません。ネットワークを確認して再試行してください。',
  'image.errors.timeout': 'アップロードがタイムアウトしました。再試行してください。',
  'image.errors.internal':
    'サーバーでアップロード処理中にエラーが発生しました。しばらくしてから再試行してください。',
  'image.errors.invalidResponse':
    'サーバーから認識できないアップロード結果が返されました。しばらくしてから再試行してください。',
  'image.errors.unknown': '画像のアップロードに失敗しました。再試行してください。',
}
