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
| Gemini API | 記事分析・台本生成 | gemini-2.0-flash、Firebase AI SDK使用、responseSchema対応 |
| VOICEVOX | 音声合成 | ローカルまたはリモートサーバー、感情パラメータ対応 |

### 追加ライブラリ

- `com.google.firebase:firebase-ai` - Firebase AI SDK (Gemini)
- `org.jsoup:jsoup` - 記事スクレイピング
- `com.squareup.okhttp3:okhttp` - HTTP通信
- `com.google.code.gson:gson` - JSONパース
- `androidx.media3:media3-*` - 音声再生・MediaSession
- `androidx.work:work-runtime-ktx` - バックグラウンド処理

## 画面構成

| 画面 | 役割 |
|------|------|
| ホーム | 記事一覧（未視聴/視聴済みアコーディオン）、URL入力（FAB）、詳細度・キャラクター選択 |
| 再生 | 音声プレイヤー、再生速度選択（0.75x〜2.0x）、感情に応じたキャラクター表示 |
| 設定 | テーマ設定（システム/ライト/ダーク） |

## 主要機能

### 記事カード操作

- タップ: 再生画面へ（完了済みの場合）
- 左スワイプ: 削除確認ダイアログ
- 右スワイプ: 視聴済み/未視聴トグル（Snackbarで元に戻す可能）

### バックグラウンド処理

各記事は個別のWorkerで処理される（WorkManagerが並列実行を管理）。
アプリを閉じても処理は継続する。

### 感情パラメータ付き台本生成

Geminiで生成する台本はセグメントごとに感情を指定：

| 感情 | 用途 | pitchScale | intonationScale |
|------|------|------------|-----------------|
| neutral | 通常の語り | 0.0 | 1.0 |
| excited | 驚き・興奮 | 0.05 | 1.25 |
| serious | 重要ポイント | -0.05 | 0.85 |
| happy | 嬉しいニュース | 0.05 | 1.18 |
| sad | 残念なニュース | -0.08 | 0.75 |
| question | 疑問 | 0.05 | 1.2 |

### 処理ステータス

- `PENDING` - 待機中
- `FETCHING_ARTICLE` - 記事取得中
- `GENERATING_SCRIPT` - 台本生成中
- `SYNTHESIZING_AUDIO` - 音声合成中
- `COMPLETED` - 完了
- `FAILED` - 失敗（エラーメッセージ表示、再試行可能）

## 環境変数

`local.properties` に以下を設定：

```properties
VOICEVOX_URL=http://192.168.x.x:50021
```

## 詳細設計

詳細は `docs/design/architecture.md` を参照。
