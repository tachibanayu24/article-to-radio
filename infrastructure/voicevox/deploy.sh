#!/bin/bash
set -e

# 設定
PROJECT_ID="${PROJECT_ID:-$(gcloud config get-value project)}"
REGION="${REGION:-asia-northeast1}"
SERVICE_NAME="voicevox"

# 公式VOICEVOXイメージ
IMAGE="voicevox/voicevox_engine:cpu-ubuntu20.04-latest"

echo "Deploying VOICEVOX to Cloud Run..."
echo "Project: $PROJECT_ID"
echo "Region: $REGION"

# Cloud Runにデプロイ
# - メモリ4GB（音声合成に必要）
# - CPU 2（処理速度向上）
# - タイムアウト300秒（長い音声合成に対応）
# - 最小インスタンス0（コスト削減、コールドスタートあり）
# - 最大インスタンス1（並列処理は不要）
# - 認証なし（アプリからアクセス）
gcloud run deploy "$SERVICE_NAME" \
  --image "$IMAGE" \
  --platform managed \
  --region "$REGION" \
  --memory 4Gi \
  --cpu 2 \
  --timeout 300 \
  --min-instances 0 \
  --max-instances 1 \
  --allow-unauthenticated \
  --port 50021

# デプロイされたURLを取得
URL=$(gcloud run services describe "$SERVICE_NAME" --region "$REGION" --format 'value(status.url)')

echo ""
echo "=========================================="
echo "VOICEVOX deployed successfully!"
echo "URL: $URL"
echo ""
echo "local.properties に以下を追加:"
echo "VOICEVOX_URL=$URL"
echo "=========================================="
