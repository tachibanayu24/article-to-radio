# Article to Radio

このアプリ固有の情報を記載する。共通ルールは `.claude/rules/android.md` を参照。

## 概要

記事のURLを入力すると、音声による要約・解説を生成するAndroidアプリ。
YouTubeの「ゆっくり解説」「ずんだもん解説」のようなポップな音声で記事を聴けるようにする。

## 固有の技術要件

### 外部API

| サービス | 用途 | 備考 |
|---------|------|------|
| Gemini API | 記事分析・台本生成 | gemini-3-flash、Google AI SDK使用 |
| VOICEVOX | 音声合成 | Cloud Runでホスティング予定 |

### 追加ライブラリ

- `com.google.ai.client.generativeai` - Gemini SDK
- `org.jsoup:jsoup` - 記事スクレイピング
- `androidx.media3:media3-exoplayer` - 音声再生
- `androidx.work:work-runtime-ktx` - バックグラウンド処理

## 画面構成

| 画面 | 役割 |
|------|------|
| ホーム | URL入力、詳細度選択、送信 |
| 履歴一覧 | 生成済み音声の一覧表示 |
| 再生 | 音声プレイヤー、記事情報表示 |
| 設定 | APIキー、VOICEVOXサーバーURL、キャラクター選択 |

## 詳細設計

詳細は `docs/design/architecture.md` を参照。
