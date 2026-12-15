# Stays backend without Firebase Cloud Functions

The Android app no longer calls Firebase Cloud Functions for the stays flow.

- Hotel search, hotel details, reviews, and rate lookup go through the Supabase Edge Function `nuitee-gateway`.
- Trip stay shortlist data remains in Firestore and is read/written with the Firebase Android SDK.
- Firebase Authentication remains the source of the signed-in user.

## Deploy the Nuitee gateway (Windows)

The Supabase project already configured by the app is `rbugosbyvqdhlmxmucuz`.

1. Install the Supabase CLI. On Windows with Scoop:

   ```powershell
   scoop bucket add supabase https://github.com/supabase/scoop-bucket.git
   scoop install supabase
   ```

2. From the repository root, sign in and link the existing project:

   ```powershell
   cd C:\Users\PC\AndroidStudioProjects\TravelMate
   supabase login
   supabase link --project-ref rbugosbyvqdhlmxmucuz
   ```

3. In the Supabase Dashboard, open **Edge Function Secrets** and create `NUITEE_API_KEY` with the Nuitee sandbox key. Do not add this value to Android, Git, or a committed `.env` file.

4. Deploy the gateway:

   ```powershell
   supabase functions deploy nuitee-gateway --no-verify-jwt
   supabase functions list --project-ref rbugosbyvqdhlmxmucuz
   ```

   `--no-verify-jwt` is required because this gateway is configured as a public function for the current demo flow. The function only accepts the four hotel actions implemented in `supabase/functions/nuitee-gateway/index.ts`.

5. Build and run the Android app. Its Supabase URL and publishable key come from the existing app configuration; Nuitee requests now target `/functions/v1/nuitee-gateway`.

## Firestore stays

Shortlist operations use `trips/{tripId}/stays/{stayId}` and `tripMembers/{tripId}/members/{uid}` directly from Android. Reads use the server source. The app checks for a joined trip member before reading or changing stays. If Firestore rules reject a request, the Firebase Console's current Firestore rules must allow the signed-in app to access those paths; merge the needed rules into the existing ruleset rather than replacing unrelated application rules.

## Verify

- `supabase functions list --project-ref rbugosbyvqdhlmxmucuz` shows `nuitee-gateway`.
- In Android, the “Tìm chỗ ở” screen returns hotel data instead of a missing-function error.
- Saving a hotel adds a `shortlist` document under the trip's `stays` subcollection; deleting it removes that document.

This does not implement prebook, payment, book, or cancellation.
