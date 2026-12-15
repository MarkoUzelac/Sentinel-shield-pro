terraform {
  required_providers {
    google-beta = {
      source  = "hashicorp/google-beta"
      version = ">= 5.0.0"
    }
  }
}

# Configure the Google Beta provider
provider "google-beta" {
  project = "gen-lang-client-0640598200" # Sentinel Shield PRO Firebase/GCP Project ID
}

# Register the Android App (com.uzylabs.sentinelshield.prosec) with the Play Integrity provider
resource "google_firebase_app_check_play_integrity_config" "default" {
  provider = google-beta

  # Active mobilesdk_app_id from app/google-services.json for com.uzylabs.sentinelshield.prosec
  app_id    = "1:39690617802:android:15d2cac3212fdfaf92c533"
  token_ttl = "3600s" # Token TTL (supported range: 30m to 7d)
}
