# 値は apply のたびにメモリ上だけで作られ、state には残らない。
# 実際に書き込まれるのは secrets_version が変わったときだけ

ephemeral "random_password" "db" {
  length  = 32
  special = false
}

ephemeral "random_password" "jwt" {
  length  = 64
  special = false
}

resource "aws_ssm_parameter" "db_password" {
  name             = "/raisetimeline/db-password"
  type             = "SecureString"
  value_wo         = ephemeral.random_password.db.result
  value_wo_version = var.secrets_version
}

resource "aws_ssm_parameter" "jwt_secret" {
  name             = "/raisetimeline/jwt-secret"
  type             = "SecureString"
  value_wo         = ephemeral.random_password.jwt.result
  value_wo_version = var.secrets_version
}
