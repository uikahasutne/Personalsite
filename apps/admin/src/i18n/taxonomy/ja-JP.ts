import type { TaxonomyMessages } from './zh-CN'

export const jaJP: TaxonomyMessages = {
  'taxonomy.eyebrow': 'コンテンツ管理',
  'taxonomy.title': 'カテゴリとタグ',
  'taxonomy.subtitle':
    '記事のカテゴリとタグをまとめて管理します。各項目を参照する記事数（下書きを含む）を確認し、新規作成・名前変更・未参照項目の削除ができます。',
  'taxonomy.tabs.label': 'カテゴリとタグの切り替え',
  'taxonomy.kind.categories': 'カテゴリ',
  'taxonomy.kind.tags': 'タグ',
  'taxonomy.kindWord.categories': 'カテゴリ',
  'taxonomy.kindWord.tags': 'タグ',

  'taxonomy.create.title': '{kind}を作成',
  'taxonomy.create.label': '{kind}名',
  'taxonomy.create.placeholder': '{kind}名を入力（1〜40 文字）',
  'taxonomy.create.hint':
    '前後の空白を除いて 1〜40 文字にしてください。同名の{kind}がある場合は競合として通知されます。',
  'taxonomy.create.submit': '{kind}を作成',
  'taxonomy.create.submitting': '作成中…',
  'taxonomy.create.success': '{kind}「{name}」を作成しました。',

  'taxonomy.validation.empty': '{kind}名を入力してください。',
  'taxonomy.validation.tooLong':
    '{kind}名は 40 文字以内にしてください（現在 {count} 文字）。',

  'taxonomy.search.label': '{kind}を検索',
  'taxonomy.search.inputLabel': '{kind}名で検索',
  'taxonomy.search.placeholder': '名前のキーワードを入力（最大 100 文字）',
  'taxonomy.search.submit': '検索',
  'taxonomy.search.reset': 'リセット',

  'taxonomy.list.label': '{kind}一覧',
  'taxonomy.list.summary': '{kind}は全 {total} 件',
  'taxonomy.list.refreshing': '一覧を更新中…',
  'taxonomy.list.loading': '{kind}一覧を読み込み中…',
  'taxonomy.list.error.title': '{kind}一覧を読み込めません',
  'taxonomy.list.error.description':
    'サーバーから{kind}一覧を取得できませんでした。ネットワークまたはバックエンドを確認して再試行してください。',
  'taxonomy.list.empty.title': '{kind}はまだありません',
  'taxonomy.list.empty.description':
    '上で{kind}を作成できます。記事の編集中に名前を入力して自動作成することもできます。',
  'taxonomy.list.emptyFiltered.title': '条件に合う{kind}がありません',
  'taxonomy.list.emptyFiltered.description':
    '現在のキーワードに一致する{kind}がありません。キーワードを調整するかフィルターを解除してください。',
  'taxonomy.list.emptyFiltered.action': 'フィルターを解除',
  'taxonomy.list.outOfRange.title': 'このページに{kind}がありません',
  'taxonomy.list.outOfRange.description':
    '指定されたページは現在の結果範囲を超えています。最初のページに戻ってください。',
  'taxonomy.list.outOfRange.action': '最初のページへ',
  'taxonomy.list.count': '参照記事',
  'taxonomy.list.countValue': '{count} 件（下書き含む）',
  'taxonomy.list.countNone': '0 件（下書き含む）',

  'taxonomy.item.rename': '名前変更',
  'taxonomy.item.renameAria': '{kind}の名前を変更：{name}',
  'taxonomy.item.delete': '削除',
  'taxonomy.item.deleteAria': '{kind}を削除：{name}',

  'taxonomy.rename.label': '{kind}名を編集',
  'taxonomy.rename.save': '保存',
  'taxonomy.rename.saving': '保存中…',
  'taxonomy.rename.cancel': 'キャンセル',
  'taxonomy.rename.success': '{kind}「{oldName}」を「{newName}」に変更しました。',

  'taxonomy.delete.title': '{kind}を削除',
  'taxonomy.delete.message': '{kind}「{name}」を削除しますか？この操作は元に戻せません。',
  'taxonomy.delete.hint':
    '項目を削除しても記事は削除・変更されません。記事（下書きを含む）から参照されている{kind}は削除できません。',
  'taxonomy.delete.confirm': '削除する',
  'taxonomy.delete.deleting': '削除中…',
  'taxonomy.delete.cancel': 'キャンセル',
  'taxonomy.delete.success': '{kind}「{name}」を削除しました。',
  'taxonomy.delete.objectLabel': '削除する{kind}',
  'taxonomy.delete.objectCount': '参照記事：{count} 件（下書き含む）',

  'taxonomy.error.conflict': '同名の{kind}が既に存在します。名前を変更して再試行してください。',
  'taxonomy.error.inUse':
    '「{name}」は {count} 件の記事（下書きを含む）から参照されているため削除できません。先にそれらの記事で参照を外すか別の{kind}に変更してください。',
  'taxonomy.error.notFound':
    'この{kind}は存在しないか削除されています。一覧を更新して最新のデータを確認してください。',
  'taxonomy.error.validation':
    '送信された名前が要件を満たしていません：前後の空白を除いて 1〜40 文字にしてください。',
  'taxonomy.error.network': 'サーバーに接続できません。ネットワークを確認して再試行してください。',
  'taxonomy.error.timeout': 'リクエストがタイムアウトしました。再試行してください。',
  'taxonomy.error.server': 'サーバー処理中にエラーが発生しました。しばらくしてから再試行してください。',
  'taxonomy.error.unauthorized': 'ログイン状態が無効になりました。再度ログインしてください。',
  'taxonomy.error.unknown': '操作に失敗しました。再試行してください。',
  'taxonomy.error.retry': '再試行',
  'taxonomy.error.close': '閉じる',

  'taxonomy.pagination.label': '{kind}一覧のページ送り',
  'taxonomy.pagination.previous': '前へ',
  'taxonomy.pagination.next': '次へ',
  'taxonomy.pagination.pageInfo': '{page} / {pages} ページ',

  'articleDelete.action': '削除',
  'articleDelete.actionAria': '下書きを削除：{title}',
  'articleDelete.publishedHint':
    '公開済みの記事は下書きに戻してからでないと削除できません。',
  'articleDelete.confirmTitle': '下書きを削除',
  'articleDelete.confirmMessage': '下書き「{title}」を削除しますか？削除後は元に戻せません。',
  'articleDelete.confirmHint':
    '記事自体のみを削除し、参照しているメディア・カテゴリ・タグは削除しません。',
  'articleDelete.confirm': '削除する',
  'articleDelete.deleting': '削除中…',
  'articleDelete.cancel': 'キャンセル',
  'articleDelete.success': '下書き「{title}」を削除しました。',
  'articleDelete.objectTitle': '記事タイトル',
  'articleDelete.objectSlug': 'スラッグ',
  'articleDelete.objectStatus': 'ステータス',
  'articleDelete.error.title': '削除に失敗しました',
  'articleDelete.error.published':
    '記事は公開済みのため直接削除できません。編集画面で下書きに戻してから削除してください。',
  'articleDelete.error.notFound':
    '記事が存在しないか削除されています。一覧を更新して最新のデータを確認してください。',
  'articleDelete.error.other':
    '下書きの削除中にエラーが発生しました。下書きは保持されています。再試行してください。',
}
