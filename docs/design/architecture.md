# Article to Radio - アーキテクチャ設計書

## 概要

記事のURLを入力すると、音声による要約・解説を生成するAndroidアプリ。
YouTubeの「ゆっくり解説」「ずんだもん解説」のようなポップな音声で、記事を聴けるようにする。

## システム構成

```
┌─────────────────────────────────────────────────────────────────┐
│                        Android アプリ                            │
│  ┌───────────┐  ┌───────────┐  ┌───────────┐  ┌───────────┐    │
│  │  URL入力   │→│  履歴一覧  │  │  再生画面  │  │  設定     │    │
│  └───────────┘  └───────────┘  └───────────┘  └───────────┘    │
│        │                              ↑                         │
│        ↓                              │                         │
│  ┌─────────────────────────────────────────────────────────┐   │
│  │              バックグラウンドサービス (キュー処理)         │   │
│  │  [記事取得] → [台本生成] → [音声生成] → [保存]           │   │
│  └─────────────────────────────────────────────────────────┘   │
│        │              │                │                        │
└────────│──────────────│────────────────│────────────────────────┘
         │              │                │
         ↓              ↓                ↓
   ┌──────────┐  ┌────────────┐  ┌─────────────────┐
   │ 記事URL   │  │ Gemini API │  │ Cloud Run       │
   │ (Web)    │  │            │  │ (VOICEVOX)      │
   └──────────┘  └────────────┘  └─────────────────┘
```

## 処理フロー

### 1. URL送信〜音声生成

```
1. ユーザーがURLと詳細度を選択して送信
2. キューに追加（Room DBに pending 状態で保存）
3. バックグラウンドサービスがキューを処理:
   a. 記事をスクレイピング（本文抽出）
   b. Gemini APIで台本生成（詳細度に応じた圧縮）
   c. VOICEVOX APIで音声生成
   d. 音声ファイルをローカル保存
   e. ステータスを completed に更新
4. 通知でユーザーに完了を知らせる
```

### 2. 詳細度と圧縮ロジック

| 詳細度 | 説明 | 圧縮率目安 |
|--------|------|-----------|
| ざっくり | 要点のみ | 元記事の 1/10 程度 |
| ほどほど | 主要な内容 | 元記事の 1/5 程度 |
| くわしく | 詳細な解説 | 元記事の 1/3 程度 |

※ 圧縮率は元記事の文字数に対する台本の文字数。
※ 音声の長さは台本の文字数から自動的に決まる（約300文字/分）。

## データモデル

### Article Entity

```kotlin
@Entity(tableName = "articles")
data class Article(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,                    // 元記事URL
    val title: String?,                 // 記事タイトル
    val summary: String?,               // 140文字以下の要約
    val detailLevel: DetailLevel,       // ざっくり/ほどほど/くわしく
    val status: ProcessingStatus,       // 処理ステータス
    val audioFilePath: String?,         // 生成された音声ファイルのパス
    val errorMessage: String?,          // エラーメッセージ
    val createdAt: Long,                // 作成日時
    val completedAt: Long?,             // 完了日時
    val publishedAt: String?,           // 記事の公開日
    val playbackPosition: Long = 0,     // 再生位置（ミリ秒）
    val duration: Long = 0,             // 音声の長さ（ミリ秒）
    val listenedAt: Long? = null        // 聴き終わった日時
)

enum class DetailLevel { BRIEF, MODERATE, DETAILED }
enum class ProcessingStatus {
    PENDING,            // 待機中
    FETCHING_ARTICLE,   // 記事取得中
    GENERATING_SCRIPT,  // 台本生成中
    SYNTHESIZING_AUDIO, // 音声合成中
    COMPLETED,          // 完了
    FAILED              // 失敗
}
```

## 外部サービス

### Gemini API (Firebase AI)

- **用途**: 記事分析、台本生成、要約生成
- **モデル**: `gemini-3-flash-preview`
- **SDK**: Firebase AI Logic SDK（responseSchema対応）
- **認証**: google-services.json（Firebaseプロジェクト）
- **出力形式**: JSON Schema指定による構造化出力

#### 台本スキーマ

```json
{
  "title": "記事タイトル",
  "summary": "記事の概要",
  "segments": [
    {"text": "セグメントテキスト", "emotion": "neutral|excited|serious|happy|sad|question"}
  ]
}
```

#### 感情パラメータ

| 感情 | 用途 | VOICEVOXへの影響 |
|------|------|-----------------|
| neutral | 通常の語り | 標準設定 |
| excited | 驚き・興奮 | 速度↑ ピッチ↑ 抑揚↑ |
| serious | 重要ポイント | 速度↓ 抑揚↓ |
| happy | 嬉しいニュース | ピッチ↑ 抑揚↑ |
| sad | 残念なニュース | 速度↓ ピッチ↓ 抑揚↓ |
| question | 疑問 | ピッチ↑ |

※ アプリ内でトークン数と推定料金をログ出力

### VOICEVOX (Cloud Run)

- **用途**: 音声合成
- **キャラクター**: ずんだもん、四国めたん等（設定で選択可能）
- **デプロイ**: Google Cloud Run
- **Dockerイメージ**: `voicevox/voicevox_engine`

## 画面構成

### 1. ホーム画面（URL入力）
- URL入力フィールド
- 詳細度選択（ざっくり/ほどほど/くわしく）
- 送信ボタン
- 処理中のキュー表示（件数）

### 2. 履歴一覧画面
- 生成済み音声の一覧
- 各アイテム: サムネイル、タイトル、要約、再生ボタン
- ステータス表示（処理中/完了/失敗）

### 3. 再生画面
- 音声プレイヤー（再生/一時停止、シークバー）
- 再生速度選択（0.75x / 1.0x / 1.25x / 1.5x / 2.0x）
- 記事タイトル、要約表示
- 元記事を開くボタン
- 再生位置は自動保存、次回起動時に復元

### 4. 設定画面
- 音声キャラクター選択（ずんだもん、四国めたん等）
- テーマ設定（システム / ライト / ダーク）

## 技術的考慮事項

### バックグラウンド処理

- **WorkManager** を使用（キュー管理、リトライ、制約条件）
- ネットワーク接続時のみ処理
- 失敗時は自動リトライ（exponential backoff）

### 音声ファイル管理

- 保存先: アプリ内部ストレージ (`filesDir`)
- フォーマット: WAV（VOICEVOXのデフォルト出力）
- ファイル名: `{articleId}.wav`

### TTS抽象化

音声合成サービスを抽象化し、将来的に別のサービスに切り替え可能にする:

```kotlin
interface TextToSpeechService {
    suspend fun synthesize(text: String, speaker: String): ByteArray
    suspend fun getAvailableSpeakers(): List<Speaker>
}

class VoicevoxService(private val baseUrl: String) : TextToSpeechService {
    // VOICEVOX実装
}

class GoogleCloudTtsService : TextToSpeechService {
    // Google Cloud TTS実装（将来の代替案）
}
```

## 開発フェーズ

### Phase 1: 基盤構築 ✅
- [x] プロジェクトセットアップ（Hilt, Room, Navigation）
- [x] データモデル定義
- [x] 基本UI（ホーム、再生、設定）

### Phase 2: コア機能 ✅
- [x] 記事スクレイピング（Jsoup）
- [x] Gemini API連携（台本生成、トークン/料金計算）
- [x] VOICEVOX連携
- [x] Firebase AI SDK移行（responseSchema対応）

### Phase 3: バックグラウンド処理 ✅
- [x] WorkManagerによるキュー処理
- [x] 詳細ステータス表示（取得中/生成中/合成中）
- [ ] 通知機能

### Phase 4: 拡張機能 ✅
- [x] 感情パラメータ付き台本生成
- [x] VOICEVOX感情パラメータ対応（速度/ピッチ/抑揚）
- [x] 再生速度選択（0.75x〜2.0x）
- [x] 再生位置保存・復元
- [x] 記事公開日表示
- [x] テーマ設定（システム/ライト/ダーク）
- [x] 記事削除機能

### Phase 5: 仕上げ
- [ ] ビルド確認・動作テスト
- [ ] Cloud Runデプロイ（VOICEVOX）
- [ ] UI調整・エラーハンドリング強化
