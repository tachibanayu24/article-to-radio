# Article to Radio

このアプリ固有の情報を記載する。共通ルールは `.claude/rules/android.md` を参照。

## 概要

記事のURLを入力すると、音声による要約・解説を生成するAndroidアプリ。
YouTubeの「ゆっくり解説」「ずんだもん解説」のようなポップな音声で記事を聴けるようにする。

## 固有の技術要件

### Firebase

このプロジェクトはFirebaseプロジェクトとして構成されている。

- `google-services.json` は `.gitignore` に含まれており、コミットされない
- Firebase AI Logic SDK を使用してGemini APIにアクセス

### 外部API

| サービス | 用途 | 備考 |
|---------|------|------|
| Gemini API | 記事分析・台本生成 | gemini-3-flash-preview、Firebase AI SDK使用、responseSchema対応 |
| VOICEVOX | 音声合成 | Cloud Runでホスティング予定、感情パラメータ対応 |

### 追加ライブラリ

- `com.google.firebase:firebase-ai` - Firebase AI SDK (Gemini)
- `org.jsoup:jsoup` - 記事スクレイピング
- `androidx.media3:media3-exoplayer` - 音声再生
- `androidx.work:work-runtime-ktx` - バックグラウンド処理

## 画面構成

| 画面 | 役割 |
|------|------|
| ホーム | 記事一覧、URL入力（FAB）、詳細度選択、削除機能 |
| 再生 | 音声プレイヤー、再生速度選択（0.75x〜2.0x）、記事情報表示 |
| 設定 | キャラクター選択、テーマ設定（システム/ライト/ダーク） |

## 主要機能

### 感情パラメータ付き台本生成

Geminiで生成する台本はセグメントごとに感情を指定：

| 感情 | 用途 | VOICEVOXパラメータ |
|------|------|-------------------|
| neutral | 通常の語り | 標準設定 |
| excited | 驚き・興奮 | 高ピッチ、強抑揚 |
| serious | 重要ポイント | 低速、低抑揚 |
| happy | 嬉しいニュース | 高ピッチ、強抑揚 |
| sad | 残念なニュース | 低ピッチ、弱抑揚 |
| question | 疑問 | 高ピッチ |

### 処理ステータス

記事処理の進行状況を詳細に表示：

- `PENDING` - 待機中
- `FETCHING_ARTICLE` - 記事取得中
- `GENERATING_SCRIPT` - 台本生成中
- `SYNTHESIZING_AUDIO` - 音声合成中
- `COMPLETED` - 完了
- `FAILED` - 失敗

## 詳細設計

詳細は `docs/design/architecture.md` を参照。
