# Android アプリ開発 共通ルール

新規Androidアプリ開発時に適用する共通ルール。

## 基本方針

- **言語**: Kotlin
- **SDK / ライブラリ**: 最新安定版を使用（alpha/beta/RC は避ける）
- **配布**: Google Play Store には公開せず、個人端末でのテスト用途

## ビルド環境

ローカルに Java がインストールされていないため、Android Studio の埋め込み JDK を使用する。

```bash
# 環境変数設定
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/tools:$PATH"
```

### Gradle コマンド

```bash
./gradlew assembleDebug      # ビルド
./gradlew installDebug       # 接続デバイスにインストール
./gradlew clean assembleDebug # クリーンビルド
```

## アーキテクチャ

MVVM + Repository パターン

```
UI (Compose) → ViewModel (StateFlow) → Repository → Data Sources
                                            ↓
                              ┌─────────────┴─────────────┐
                              │                           │
                         Room Database              外部 API
```

## パッケージ構成

```
app/src/main/java/com/tachibanayu24/{appname}/
├── MainActivity.kt
├── {AppName}Application.kt
├── api/              # 外部API通信
├── auth/             # 認証関連
├── data/
│   ├── dao/          # Room DAO
│   ├── entity/       # Room Entity
│   └── repository/   # Repository実装
├── di/               # Hilt modules
├── service/          # Foreground Service など
├── receiver/         # BroadcastReceiver
├── ui/
│   ├── components/   # 再利用可能なComposable
│   ├── navigation/   # Navigation設定
│   ├── screens/      # 画面Composable
│   └── theme/        # Color, Theme, Type
└── util/             # ユーティリティ
```

## 技術スタック

| カテゴリ | ライブラリ |
|---------|-----------|
| UI | Jetpack Compose + Material3 |
| DI | Hilt |
| 非同期処理 | Kotlin Coroutines + Flow |
| ナビゲーション | Navigation Compose |
| ローカルDB | Room + KSP |
| 画像読み込み | Coil |
| ネットワーク | Retrofit + OkHttp（必要時） |
| ロギング | Timber |

### Compose BOM

Compose の依存関係は BOM で管理する:

```kotlin
implementation(platform("androidx.compose:compose-bom:2025.01.00"))
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.material3:material3")
```

## アイコン・画像リソース

ソース画像は `.claude/rules/images/` に配置済み。

### アプリアイコン: `hokori.jpg`
- hokori は飼いうさぎのイラスト
- ソース: `.claude/rules/images/hokori.jpg`
- 配置先: `app/src/main/res/mipmap-*/ic_launcher.png`
- 解像度別サイズにリサイズして配置:
  - mdpi: 48x48, hdpi: 72x72, xhdpi: 96x96, xxhdpi: 144x144, xxxhdpi: 192x192

### アプリ内画像: `hokori_transparent.png`
- 背景透過版
- ソース: `.claude/rules/images/hokori_transparent.png`
- 配置先: `app/src/main/res/drawable/hokori_transparent.png`

## ドキュメント

設計書や Claude との会話ログなどは `docs/` ディレクトリに配置する。

```
docs/
├── design/           # 設計書
├── conversations/    # Claude との会話ログ・決定事項
└── specs/            # 仕様書
```

## 署名・セキュリティ

- デバッグビルドはデフォルトのデバッグキーストアを使用
- `local.properties` は git にコミットしない
- API キーなどの機密情報は `local.properties` または環境変数で管理

## 注意事項

- テスト端末の USB デバッグを有効にしておくこと
- Google API を使う場合は Google Cloud Console でプロジェクト作成・OAuth設定が必要
