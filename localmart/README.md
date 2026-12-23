# LocalMart — Free Neighborhood Buy & Sell Marketplace

**Tagline:** *Buy Nearby. Sell Easily. Connect Locally.*

LocalMart is a native Android marketplace built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room Database**, and **Supabase Free** (PostgreSQL + Auth + Storage + Realtime). It is designed to operate with **zero paid APIs, zero commissions, zero listing charges, and zero mandatory advertisements**.

## Tech Stack (100% Free & Open Source)

| Layer | Technology |
|---|---|
| Android App | Kotlin, Jetpack Compose, Material 3 |
| Local Caching | Room Database (offline cache & recently viewed) |
| Networking | Retrofit, OkHttp, Moshi |
| Image Loading | Coil |
| Image Compression | Native Android Bitmap + ExifInterface (JPEG/WebP) |
| Location | Android Native `LocationManager` + `Geocoder` (no paid maps) |
| Backend / DB | Supabase Free (PostgreSQL) |
| Auth | Supabase Auth (Email/Password + reset + email verification) |
| Storage | Supabase Storage (`listing-images`, `avatars`) |
| Real-time Chat & Notifications | Supabase Realtime WebSockets (Phoenix v1.0.0) |
| CI/CD APK Build | GitHub Actions (`app-debug.apk` artifact) |

## Features Implemented

- **Home & Discovery:** Brand header, location selector (GPS or manual State/City/Area), search bar, filters, grid/list view toggle, categories row, nearby finds, recently viewed (Room), pagination.
- **Categories:** 15 seeded categories + subcategories manageable directly from PostgreSQL.
- **Sell & Edit Listing:** Zero-permission multi-photo Android Photo Picker (`PickMultipleVisualMedia`), camera capture (`FileProvider`), preview/remove/reorder (cover image), local compression, upload progress with retries, max 8 photos, negotiable toggle, contact preference, Draft & Active modes.
- **Product Details:** Swipeable photo gallery, condition/brand pills, locality & approximate distance, seller card & other listings, Share intent, Favourite toggle, Report listing, Call Seller (only with explicit consent), Chat with Seller.
- **Search & Filters:** Server-side `search_listings` RPC filtering by query, category, subcategory, condition, min/max price, distance radius (1/5/10/25/50 km/Anywhere), negotiable-only, and sorting (Newest, Price Low/High, Nearest).
- **Real-time Chat:** Buyer/seller conversation threads prevented from duplication via `get_or_create_conversation` RPC, live incoming messages over Supabase Realtime, unread badges, block/unblock user, report conversation.
- **Auth & Profile:** Register, login, logout, password reset, profile edit with avatar compression, phone visibility consent toggle, My Listings (Active/Sold/Drafts), Favourites synced across devices, in-app Realtime notifications, Dark Mode, Account Deletion (`delete_my_account` RPC).
- **Localization-ready:** All UI copy lives in `app/src/main/res/values/strings.xml`, ready for Telugu, Tamil, and Hindi translations.

## Setup Guides

- **[Supabase Setup Guide](docs/SUPABASE_SETUP.md)** — Create your free backend, run SQL migration, configure Auth & Storage RLS.
- **[GitHub Actions & APK Deployment Guide](docs/GITHUB_DEPLOYMENT.md)** — Build & download `app-debug.apk` without Android Studio.

## Free-Tier Limits & Transparency

Free tiers have real quotas and are never unlimited:
- **Supabase Free Database:** ~500 MB PostgreSQL storage. Keep listings paginated; projects pause after 7 days of inactivity on free tier (resume anytime in dashboard).
- **Supabase Free Storage:** ~1 GB file storage. LocalMart compresses photos locally to ~100–450 KB and caps listings at 8 photos to stretch quota.
- **Supabase Free Realtime:** Limited concurrent WebSocket connections. LocalMart unsubscribes immediately when leaving a chat thread.
- **GitHub Actions Free:** Generous monthly minutes for public repos; standard quota for private repos.

## Security Highlights

- **Zero hardcoded secrets** — `SUPABASE_URL` and public `SUPABASE_ANON_KEY` are injected via `.env` / AI Studio Secrets / GitHub Secrets into `BuildConfig`. Never include a `service_role` key in the Android app.
- **Strict Row Level Security (RLS)** on all 11 tables in `supabase/migrations/001_localmart_schema.sql`.
- **Owner-only storage policies** scoped to `<auth.uid()>/` paths.
- **Least-privilege permissions** — zero broad storage permissions (`READ_EXTERNAL_STORAGE`/`READ_MEDIA_IMAGES` omitted).
