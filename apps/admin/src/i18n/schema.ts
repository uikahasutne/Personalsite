import type { zhCN } from './locales/zh-CN'

type DeepString<T> = {
  [K in keyof T]: T[K] extends string ? string : DeepString<T[K]>
}

export type Messages = DeepString<typeof zhCN>

type MessagePaths<T> = {
  [K in keyof T & string]: T[K] extends string ? K : `${K}.${MessagePaths<T[K]>}`
}[keyof T & string]

export type MessageKey = MessagePaths<Messages>

export type Locale = 'zh-CN' | 'en-US' | 'ja-JP'
