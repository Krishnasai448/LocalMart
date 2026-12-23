# Supabase Free Backend Setup Guide

LocalMart connects directly to your own **free Supabase project** (no credit card required).

## 1. Create a Free Supabase Project

1. Go to [https://supabase.com](https://supabase.com) and sign in with GitHub or email.
2. Click **New project**.
3. Choose the **Free** plan, enter a name (e.g., `localmart`), set a strong database password, and select the region closest to your users.
4. Wait ~1–2 minutes for provisioning to complete.

## 2. Run the Database Migration (All 11 Tables + RLS + Storage + Realtime)

1. In your Supabase dashboard, open **SQL Editor** → **New query**.
2. Copy the entire contents of `supabase/migrations/001_localmart_schema.sql`.
3. Paste into the editor and click **Run**.

This single idempotent migration sets up:
- All 11 tables: `profiles`, `categories`, `listings`, `listing_images`, `favourites`, `conversations`, `conversation_participants`, `messages`, `reports`, `blocked_users`, `notifications`.
- 15 initial marketplace categories + common subcategories.
- `haversine_km()` distance calculation + `search_listings()` paginated search/filter RPC.
- `get_or_create_conversation()` duplicate-free chat RPC.
- `delete_my_account()` self-service account deletion RPC.
- Row Level Security (RLS) policies protecting every table.
- Anti-spam triggers (max 8 photos/listing, max 25 listings/day per account, role/verification tamper protection).
- Storage buckets (`listing-images` and `avatars`) with MIME & size limits and owner-only write policies.
- Realtime publication for `messages` and `notifications`.

## 3. Configure Authentication

1. Open **Authentication → Providers → Email**.
2. Ensure **Email** provider is enabled.
3. Optional: keep **Confirm email** enabled for verified accounts (or disable temporarily during local testing).
4. Do **not** enable paid SMS OTP providers.

## 4. Copy Your Public API Credentials

1. Open **Settings → API** in Supabase.
2. Copy:
   - **Project URL** (`https://<project-ref>.supabase.co`)
   - **`anon` `public` key**
3. **NEVER copy or put the `service_role` key inside the Android app.**

## 5. Connect LocalMart to Supabase

- **In AI Studio:** Open the **Secrets** panel and add:
  - `SUPABASE_URL` = your Project URL
  - `SUPABASE_ANON_KEY` = your public `anon` key
- **Locally / GitHub Actions:** Add them to a local gitignored `.env` file (or as GitHub Repository Secrets for CI builds).

Rebuild the app. LocalMart will immediately switch from the setup banner to live PostgreSQL, Auth, Storage, and Realtime!

## 6. Security Verification Checklist

- [ ] Attempting to edit/delete another user's listing returns HTTP 403/empty update.
- [ ] Attempting to read messages from a conversation you are not part of returns empty.
- [ ] Attempting to change `profiles.role` to `'admin'` raises an error.
- [ ] Uploading into another user's `<uid>/` storage folder is blocked by RLS.
