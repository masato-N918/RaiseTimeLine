# バケット名は全世界で一意にする必要があるので、末尾にランダムな文字が付く

resource "aws_s3_bucket" "images" {
  bucket_prefix = "${local.name}-images-prod-"
}

# ビルドし直せるので、環境を削除するときは中身ごと消してよい
resource "aws_s3_bucket" "frontend" {
  bucket_prefix = "${local.name}-frontend-prod-"
  force_destroy = true
}

locals {
  # バケットごとに、読み取りを許可する CloudFront
  buckets = {
    images   = { bucket = aws_s3_bucket.images, distribution_arn = aws_cloudfront_distribution.images.arn }
    frontend = { bucket = aws_s3_bucket.frontend, distribution_arn = aws_cloudfront_distribution.app.arn }
  }
}

resource "aws_s3_bucket_public_access_block" "main" {
  for_each = local.buckets

  bucket                  = each.value.bucket.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "main" {
  for_each = local.buckets

  bucket = each.value.bucket.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

data "aws_iam_policy_document" "bucket" {
  for_each = local.buckets

  statement {
    sid       = "AllowCloudFront"
    actions   = ["s3:GetObject"]
    resources = ["${each.value.bucket.arn}/*"]

    principals {
      type        = "Service"
      identifiers = ["cloudfront.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "AWS:SourceArn"
      values   = [each.value.distribution_arn]
    }
  }
}

resource "aws_s3_bucket_policy" "main" {
  for_each = local.buckets

  bucket = each.value.bucket.id
  policy = data.aws_iam_policy_document.bucket[each.key].json

  depends_on = [aws_s3_bucket_public_access_block.main]
}
