variable "region" {
  description = "リソースを作るリージョン"
  type        = string
  default     = "ap-northeast-1"
}

variable "image_tag" {
  description = "動かすバックエンドのイメージのタグ（git の短い SHA）。infra/deploy.sh が渡す"
  type        = string
}

variable "desired_count" {
  description = "動かすタスク数。0 にするとアプリを止められる"
  type        = number
  default     = 1
}

variable "db_deletion_protection" {
  description = "RDS の削除保護。環境ごと削除するときだけ false にする"
  type        = bool
  default     = true
}

variable "secrets_version" {
  description = "DB パスワードと JWT 秘密鍵の版。数字を上げて apply すると両方作り直す"
  type        = number
  default     = 1
}
