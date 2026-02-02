# VOICEVOX Cloud Run デプロイ

VOICEVOXエンジンをGoogle Cloud Runにデプロイする手順。

## 前提条件

- Google Cloud CLI (`gcloud`) がインストール済み
- プロジェクトが設定済み（`gcloud config set project YOUR_PROJECT_ID`）
- Cloud Run API が有効化済み

## デプロイ

```bash
cd infrastructure/voicevox
chmod +x deploy.sh
./deploy.sh
```

## 設定

デプロイ完了後、表示されたURLを `local.properties` に設定：

```properties
VOICEVOX_URL=https://voicevox-xxxxx-an.a.run.app
```

## 料金目安

Cloud Run の料金（2024年時点、asia-northeast1）：

| リソース | 単価 |
|---------|------|
| vCPU | $0.00002400/秒 |
| メモリ | $0.00000250/秒/GB |
| リクエスト | $0.40/100万リクエスト |

### 使用例の試算

1記事あたり平均30セグメント、各セグメント平均5秒の処理時間と仮定：

- 1記事 = 30セグメント × 5秒 = 150秒
- CPU(2vCPU): 150秒 × 2 × $0.000024 = $0.0072
- メモリ(4GB): 150秒 × 4 × $0.0000025 = $0.0015
- **1記事あたり約 $0.01（約1.5円）**

※コールドスタート時は起動時間分も加算

## 注意事項

- `--allow-unauthenticated` で認証なしアクセスを許可している
- 本番運用では認証を追加することを推奨
- 最小インスタンス0のため、初回アクセス時にコールドスタート（30秒程度）あり
- 頻繁に使う場合は `--min-instances 1` を検討（常時課金）

## トラブルシューティング

### デプロイが失敗する

```bash
# Cloud Run API を有効化
gcloud services enable run.googleapis.com

# 権限を確認
gcloud projects get-iam-policy YOUR_PROJECT_ID
```

### 音声合成がタイムアウトする

長い記事の場合、タイムアウトを延長：

```bash
gcloud run services update voicevox --timeout 600
```
