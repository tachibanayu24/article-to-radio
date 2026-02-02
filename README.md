# ボイボ解説

記事のURLを入力すると、ずんだもんや四国めたんなどのキャラクターが音声で解説してくれるAndroidアプリ。

## 機能

- 記事URLから自動で内容を取得・要約
- Gemini AIによる台本生成（感情パラメータ付き）
- VOICEVOXによる音声合成
- バックグラウンド処理（アプリを閉じても継続）
- 再生速度調整（0.75x〜2.0x）
- 視聴済み管理

## スクリーンショット

（TODO）

## セットアップ

### 必要なもの

- Android Studio
- Firebase プロジェクト（Gemini API用）
- VOICEVOX サーバー（ローカルまたはリモート）

### 手順

1. リポジトリをクローン

```bash
git clone https://github.com/tachibanayu24/article-to-radio.git
cd article-to-radio
```

2. Firebase設定

- Firebase Consoleでプロジェクトを作成
- `google-services.json` をダウンロードして `app/` に配置

3. VOICEVOX設定

`local.properties` に以下を追加：

```properties
VOICEVOX_URL=http://192.168.x.x:50021
```

4. ビルド

```bash
./gradlew assembleDebug
```

## 使い方

1. **記事を追加**: FAB（+ボタン）をタップしてURLを入力
2. **詳細度を選択**: ざっくり / ほどほど / くわしく
3. **キャラクターを選択**: ずんだもん / 四国めたん など
4. **追加**: 処理がバックグラウンドで開始
5. **再生**: 完了した記事カードをタップ

### カード操作

- **左スワイプ**: 削除
- **右スワイプ**: 視聴済み/未視聴を切り替え

## 技術スタック

- Kotlin
- Jetpack Compose + Material3
- Hilt（DI）
- Room（ローカルDB）
- WorkManager（バックグラウンド処理）
- Media3（音声再生）
- Firebase AI SDK（Gemini API）
- OkHttp + Gson（HTTP通信）

## ライセンス

MIT
