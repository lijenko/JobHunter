variable "project" {
  type    = string
  default = "jobhunter"
}

variable "region" {
  type    = string
  default = "sa-east-1"
}

variable "availability_zones" {
  type    = list(string)
  default = ["sa-east-1a", "sa-east-1c"]
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "container_image" {
  description = "Imagem da aplicacao no ECR, com tag imutavel (ex.: <conta>.dkr.ecr.sa-east-1.amazonaws.com/jobhunter:1.0.0)"
  type        = string
}

variable "certificate_arn" {
  description = "Certificado do ACM usado no listener HTTPS do ALB"
  type        = string
}

variable "app_secret_arn" {
  description = "Segredo do Secrets Manager com ADMIN_PASSWORD, TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID e AI_API_KEY"
  type        = string
}

variable "app_base_url" {
  type = string
}

variable "admin_username" {
  type = string
}

variable "desired_count" {
  type    = number
  default = 1
}

variable "task_cpu" {
  type    = number
  default = 512
}

variable "task_memory" {
  type    = number
  default = 1024
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_allocated_storage" {
  type    = number
  default = 20
}

variable "log_retention_days" {
  type    = number
  default = 365
}

