#!/usr/bin/env bash
# 本番へのデプロイ（docs/07_infrastructure.md）。Windows では Git Bash で実行する。
#   使い方: infra/deploy.sh [terraform apply に渡す引数]
# 前提: AWS CLI の認証、Docker の起動、infra/ で terraform init 済み
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."
REGION=ap-northeast-1
REPO=raisetimeline-backend

if [[ -n "$(git status --porcelain)" ]]; then
  echo "コミットしていない変更があります。イメージのタグ（SHA）と中身がずれるので、先にコミットしてください" >&2
  exit 1
fi
TAG=$(git rev-parse --short=12 HEAD)
export TF_VAR_image_tag=$TAG

echo "== ビルド（$TAG）"
rm -rf backend/build/libs frontend/dist
(cd backend && ./gradlew --console=plain -q bootJar) &
backend_pid=$!
(cd frontend && npm ci --silent && npm run build --silent) &
frontend_pid=$!
# 片方が失敗しても、もう片方の終了を待ってから止める
status=0
wait "$backend_pid" || status=1
wait "$frontend_pid" || status=1
[[ $status -eq 0 ]] || { echo "ビルドに失敗しました" >&2; exit 1; }

echo "== イメージを ECR へ送る"
# 初回だけ、サービスより先に ECR を作る
if ! aws ecr describe-repositories --region "$REGION" --repository-names "$REPO" >/dev/null 2>&1; then
  terraform -chdir=infra apply -target=aws_ecr_repository.backend "$@"
fi
REPO_URL=$(aws ecr describe-repositories --region "$REGION" --repository-names "$REPO" \
  --query 'repositories[0].repositoryUri' --output text)
# 同じコミットのイメージがあれば送らない（タグは上書きできない設定にしている）
if ! aws ecr describe-images --region "$REGION" --repository-name "$REPO" \
  --image-ids "imageTag=$TAG" >/dev/null 2>&1; then
  aws ecr get-login-password --region "$REGION" |
    docker login --username AWS --password-stdin "${REPO_URL%%/*}"
  docker build --platform linux/arm64 --provenance=false -t "$REPO_URL:$TAG" backend
  docker push "$REPO_URL:$TAG"
fi

echo "== インフラとバックエンドを更新する（新しいタスクが正常になるまで待つ）"
terraform -chdir=infra apply "$@"

echo "== フロントを配置する"
BUCKET=$(terraform -chdir=infra output -raw frontend_bucket)
DISTRIBUTION=$(terraform -chdir=infra output -raw app_distribution_id)
# ファイル名にハッシュが付くので長くキャッシュできる。開いたままの古い画面のために、前の版の assets は消さない
aws s3 sync frontend/dist/assets "s3://$BUCKET/assets" --region "$REGION" \
  --cache-control "public, max-age=31536000, immutable"
aws s3 sync frontend/dist "s3://$BUCKET" --region "$REGION" --exclude "assets/*" \
  --cache-control "no-cache"
MSYS_NO_PATHCONV=1 aws cloudfront create-invalidation --distribution-id "$DISTRIBUTION" \
  --paths "/index.html" "/favicon.svg" --query 'Invalidation.Status' --output text

echo "== 完了: $(terraform -chdir=infra output -raw app_url)"
