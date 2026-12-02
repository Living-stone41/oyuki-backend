# Oyuki Termii SMS setup

This backend uses Termii for phone registration/password-reset OTP delivery and for SMS copies of in-app notifications. Email OTP continues to use the existing Resend integration.

## Railway variables

Add these variables to the backend service in Railway:

- `OYUKI_SMS_ENABLED=true`
- `TERMII_API_KEY` = API key from the Oyuki Termii account
- `TERMII_SENDER_ID` = approved sender ID (for example `OYUKI`; it must be approved by Termii before production delivery)
- `TERMII_CHANNEL=dnd` (use a channel supported by the Termii account/route)

Do not put the API key in frontend JavaScript, source control, or a message to anyone. If the sender ID is not yet approved, use a sender ID Termii has explicitly enabled for the account while testing.

## What the integration changes

- Phone registration OTP: uses the existing backend-generated six-digit OTP, stored as a BCrypt hash in the existing verification-token table, and sends it using Termii.
- Phone password-reset OTP: uses the existing password-reset token flow and sends the generated code using Termii.
- Email registration/password-reset OTP: unchanged; continues through Resend.
- In-app notifications: after creating the existing notification, the service attempts an SMS to the recipient if a phone number exists and SMS is enabled. SMS provider errors are logged and do not prevent the in-app notification from being saved.

## Phone format

Nigerian phone numbers are normalized to Termii's international format, e.g. `08012345678` becomes `2348012345678`.

## Test checklist

1. Keep `OYUKI_SMS_ENABLED=false` until the Termii API key and sender ID are configured.
2. Set the Railway variables and deploy.
3. Register a test account using a phone number you control; confirm the SMS OTP arrives.
4. Verify registration using the OTP; confirm the normal backend verification flow succeeds.
5. Request a password reset using that phone number and verify the reset OTP.
6. Trigger a test order notification for a user with a phone number; confirm both the in-app notification and SMS arrive.
7. Confirm an email-based registration still receives its OTP through Resend.

## Important limitations / operational notes

- This implementation sends SMS synchronously from the notification service. For high volume, move SMS sending to a durable queue/outbox so provider latency does not delay API requests and messages can be retried safely.
- The notification service sends SMS for every notification created through its two `sendNotification` overloads. Review promotional/broadcast notification types and user SMS consent before enabling broad campaigns.
- Termii API acceptance is not the same as handset delivery. Check message delivery reports in the Termii dashboard.
- Maven packaging could not be run in the editing environment because the Maven wrapper distribution could not be downloaded. Run `mvnw.cmd -DskipTests package` on Windows (or `./mvnw -DskipTests package` where Maven is installed) before deploying.
