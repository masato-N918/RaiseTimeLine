output "app_url" {
  description = "公開 URL"
  value       = "https://${aws_cloudfront_distribution.app.domain_name}"
}

output "image_url" {
  description = "画像の配信元"
  value       = "https://${aws_cloudfront_distribution.images.domain_name}"
}

output "app_distribution_id" {
  value = aws_cloudfront_distribution.app.id
}

output "frontend_bucket" {
  value = aws_s3_bucket.frontend.bucket
}

output "images_bucket" {
  value = aws_s3_bucket.images.bucket
}
