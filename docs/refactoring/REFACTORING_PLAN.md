# リファクタリング計画

## 概要

このドキュメントは「ボイボ解説」アプリの継続的な改修を無理なく行うためのリファクタリング計画です。
コードベース全体を分析し、優先度別に改善項目をまとめています。

## 現状評価

### 良い点
- MVVM + Repository パターンが適切に実装されている
- Hilt による依存性注入が活用されている
- パッケージ構成が明確で整理されている
- StateFlow/Flow によるリアクティブなデータフローが実装されている

### 改善が必要な点
- テストコードが存在しない
- 一部でコードの重複がある
- エラーハンドリングが不十分な箇所がある
- マジックナンバーが散在している

---

## フェーズ1: 高優先度（バグリスク・安定性）

### 1.1 VoicevoxService の設計改善

**問題:**
- `ArticleProcessingWorker` 内で `VoicevoxService()` を毎回新規インスタンス化している
- Singleton として注入されている `voicevoxService` と別に作成しており、一貫性がない
- OkHttpClient が毎回再作成されるパフォーマンス問題

**解決策:**

```kotlin
// Option A: ファクトリパターン
@Singleton
class VoicevoxServiceFactory @Inject constructor() {
    fun create(speakerName: String): VoicevoxService {
        return VoicevoxService().apply { setSpeaker(speakerName) }
    }
}

// Option B: メソッドにスピーカーを渡す（無状態化）
suspend fun synthesizeSegmentsWithTimeline(
    segments: List<ScriptSegment>,
    pronunciations: List<Pronunciation>,
    speakerName: String  // 追加
): SynthesisResult
```

**対象ファイル:**
- `api/VoicevoxService.kt`
- `service/ArticleProcessingWorker.kt`

---

### 1.2 エラーハンドリングの強化

**問題箇所と修正:**

| ファイル | 問題 | 修正 |
|---------|------|------|
| `GeminiService.kt` | 不明な感情タイプをサイレントに無視 | ログ出力を追加 |
| `ArticleFetcher.kt` | 例外チェーンが切れている | cause を渡す |
| `VoicevoxService.kt` | HTTPエラー時にボディを無視 | エラーメッセージに含める |
| `PlayerViewModel.kt` | audioFilePath が null 時の処理なし | エラー状態を追加 |

**修正例:**

```kotlin
// GeminiService.kt
val emotion = try {
    Emotion.valueOf(emotionStr.uppercase())
} catch (e: Exception) {
    Timber.w("Unknown emotion: $emotionStr, defaulting to NEUTRAL")
    Emotion.NEUTRAL
}

// ArticleFetcher.kt
throw Exception("記事の取得に失敗しました: ${e.message}", e)  // cause を追加
```

**対象ファイル:**
- `api/GeminiService.kt`
- `api/ArticleFetcher.kt`
- `api/VoicevoxService.kt`
- `ui/screens/player/PlayerViewModel.kt`

---

### 1.3 JSON パース処理の安全化

**問題:**
- `GeminiService.kt` と `PlayerViewModel.kt` で Regex ベースの JSON パース
- 脆弱でメンテナンスしにくい

**解決策:**
kotlinx.serialization または Gson を使用

```kotlin
// data/model/EmotionTimelineEntry.kt
@Serializable
data class EmotionTimelineEntry(
    val text: String,
    val emotion: String,
    val startMs: Long,
    val endMs: Long
)

// 使用例
val timeline: List<EmotionTimelineEntry> = Json.decodeFromString(json)
```

**対象ファイル:**
- `api/GeminiService.kt`
- `ui/screens/player/PlayerViewModel.kt`
- 新規: `data/model/EmotionTimelineEntry.kt`

---

## フェーズ2: 中優先度（保守性・重複削除）

### 2.1 日付フォーマットの統一

**問題:**
- `HomeScreen.kt`, `HistoryScreen.kt`, `PlayerScreen.kt` で各自フォーマット関数を持つ

**解決策:**

```kotlin
// util/DateFormatter.kt
object DateFormatter {
    private val cardFormat = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
    private val historyFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())

    fun formatCardDate(timestamp: Long): String = cardFormat.format(Date(timestamp))
    fun formatHistoryDate(timestamp: Long): String = historyFormat.format(Date(timestamp))
    fun formatPlaybackTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }
}
```

**対象ファイル:**
- 新規: `util/DateFormatter.kt`
- `ui/screens/home/HomeScreen.kt`
- `ui/screens/history/HistoryScreen.kt`
- `ui/screens/player/PlayerScreen.kt`

---

### 2.2 共通コンポーネントの抽出

**問題:**
- `StatusIcon` が `HomeScreen.kt` と `HistoryScreen.kt` で重複

**解決策:**

```kotlin
// ui/components/StatusIcon.kt
@Composable
fun ProcessingStatusIcon(
    status: ProcessingStatus,
    isListened: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = when {
        isListened -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
        status == ProcessingStatus.COMPLETED -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
        status == ProcessingStatus.FAILED -> Icons.Default.Error to MaterialTheme.colorScheme.error
        else -> Icons.Default.HourglassEmpty to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier)
}
```

**対象ファイル:**
- 新規: `ui/components/StatusIcon.kt`
- `ui/screens/home/HomeScreen.kt`
- `ui/screens/history/HistoryScreen.kt`

---

### 2.3 HomeScreen の分割

**問題:**
- `HomeScreen.kt` が 600行以上と大きすぎる
- 再コンポーズのパフォーマンス低下リスク

**解決策:**
ファイルを分割

```
ui/screens/home/
├── HomeScreen.kt          # メイン画面（ルート）
├── HomeViewModel.kt       # 既存
├── ArticleCard.kt         # 記事カードコンポーネント
├── AddArticleSheet.kt     # 記事追加ボトムシート
└── DetailLevelSelector.kt # 詳細度選択コンポーネント
```

---

### 2.4 Settings 管理の統一

**問題:**
- `SettingsDataStore.kt` が Context 拡張関数として実装
- Repository パターンと一貫性がない

**解決策:**

```kotlin
// data/repository/SettingsRepository.kt
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.settingsDataStore

    val selectedCharacter: Flow<String> = dataStore.data.map {
        it[SELECTED_SPEAKER_KEY] ?: "zundamon"
    }
    val themeMode: Flow<ThemeMode> = dataStore.data.map { ... }
    val playbackSpeed: Flow<Float> = dataStore.data.map { ... }

    suspend fun setCharacter(characterId: String) { ... }
    suspend fun setThemeMode(mode: ThemeMode) { ... }
    suspend fun setPlaybackSpeed(speed: Float) { ... }
}
```

**対象ファイル:**
- `data/SettingsDataStore.kt` → `data/repository/SettingsRepository.kt`
- `ui/screens/settings/SettingsViewModel.kt`
- `ui/screens/player/PlayerViewModel.kt`

---

## フェーズ3: 低優先度（品質向上）

### 3.1 定数の整理

**散在しているマジックナンバー:**

| 値 | 場所 | 定数名 |
|----|------|--------|
| `3` | VoicevoxService | `DEFAULT_SPEAKER_ID` |
| `44` | VoicevoxService | `WAV_HEADER_SIZE` |
| `50000` | ArticleFetcher | `MAX_CONTENT_LENGTH` |
| `listOf(0.75f, 1.0f, ...)` | PlayerScreen | `PLAYBACK_SPEEDS` |
| `3000L` | PlayerScreen | `AUTO_SCROLL_DELAY_MS` |

**解決策:**
各ファイルの companion object に定数を追加

---

### 3.2 KDoc コメントの追加

**対象:**
- 公開 API（Repository, Service のpublic関数）
- 複雑なロジック（WAV結合処理など）

```kotlin
/**
 * セグメントリストを音声合成してWAVファイルを結合する
 *
 * @param segments 感情付きテキストセグメントのリスト
 * @param pronunciations 英語→読み仮名の変換辞書
 * @return 結合された音声データとタイムライン情報
 * @throws Exception 音声合成に失敗した場合
 */
suspend fun synthesizeSegmentsWithTimeline(
    segments: List<ScriptSegment>,
    pronunciations: List<Pronunciation> = emptyList()
): SynthesisResult
```

---

### 3.3 音声ファイルの保存先整理

**現状:**
```kotlin
File(context.filesDir, "audio_${article.id}.wav")
```

**改善:**
```kotlin
// 専用ディレクトリに整理
val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
File(audioDir, "${article.id}.wav")
```

---

## フェーズ4: テスト導入

### 4.1 Unit Tests（優先）

| 対象 | テスト内容 |
|------|-----------|
| `GeminiService.parseScriptResponse()` | JSON パースの正常系・異常系 |
| `ArticleFetcher.cleanText()` | HTML クリーニング |
| `PlayerViewModel.parseEmotionTimeline()` | タイムライン JSON パース |
| `DateFormatter` | 各フォーマット関数 |
| `CharacterUtil` | キャラクター情報取得 |

### 4.2 Integration Tests

| 対象 | テスト内容 |
|------|-----------|
| `ArticleRepository` | CRUD 操作 |
| `ArticleProcessingWorker` | 処理フロー（モック使用） |

### 4.3 UI Tests

| 対象 | テスト内容 |
|------|-----------|
| `HomeScreen` | 記事追加・削除フロー |
| `PlayerScreen` | 再生コントロール |
| `SettingsScreen` | 設定保存 |

### テスト環境セットアップ

```kotlin
// build.gradle.kts に追加
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation("app.cash.turbine:turbine:1.0.0")  // Flow testing

    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
```

---

## 実施スケジュール（推奨）

| フェーズ | 期間目安 | 内容 |
|---------|---------|------|
| フェーズ1 | 1-2週間 | 高優先度（安定性向上） |
| フェーズ2 | 2-3週間 | 中優先度（保守性向上） |
| フェーズ3 | 1週間 | 低優先度（品質向上） |
| フェーズ4 | 継続的 | テスト追加 |

---

## チェックリスト

### フェーズ1
- [ ] VoicevoxService の設計改善
- [ ] エラーハンドリング強化（GeminiService）
- [ ] エラーハンドリング強化（ArticleFetcher）
- [ ] エラーハンドリング強化（VoicevoxService）
- [ ] エラーハンドリング強化（PlayerViewModel）
- [ ] JSON パース処理の安全化

### フェーズ2
- [ ] DateFormatter ユーティリティ作成
- [ ] StatusIcon コンポーネント共通化
- [ ] HomeScreen 分割
- [ ] SettingsRepository 作成

### フェーズ3
- [ ] 定数の整理
- [ ] KDoc コメント追加
- [ ] 音声ファイル保存先整理

### フェーズ4
- [ ] テスト環境セットアップ
- [ ] GeminiService テスト
- [ ] ArticleFetcher テスト
- [ ] PlayerViewModel テスト
- [ ] ArticleRepository テスト

---

## 注意事項

1. **破壊的変更を避ける**: 各フェーズは独立して実施可能。一度に全てを変更しない
2. **動作確認を忘れずに**: 各変更後に手動テストで動作確認
3. **Git ブランチ戦略**: フェーズごとにブランチを切り、レビュー後にマージ
4. **ドキュメント更新**: 大きな変更時は `CLAUDE.md` や `architecture.md` も更新
