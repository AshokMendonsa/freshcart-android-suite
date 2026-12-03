<div align="center">

# FreshCart Android Suite

Two native Android applications and two lightweight backend services for an on-demand grocery delivery platform built around a shared Firebase project.

[![CI](https://img.shields.io/github/actions/workflow/status/AshokMendonsa/freshcart-android-suite/ci.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=Build)](https://github.com/AshokMendonsa/freshcart-android-suite/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/AshokMendonsa/freshcart-android-suite?style=for-the-badge&logo=android&logoColor=white&color=16A34A&label=APK%20Release)](https://github.com/AshokMendonsa/freshcart-android-suite/releases/latest)
[![Platform](https://img.shields.io/badge/Android-API%2023--36-3DDC84?style=for-the-badge&logo=android&logoColor=black)](#tech-stack)
[![Languages](https://img.shields.io/badge/Java%2017%20%2B%20Kotlin-1.9-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](#tech-stack)
[![Firebase](https://img.shields.io/badge/Firebase-BoM%2033.7-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](#architecture)
[![Stripe](https://img.shields.io/badge/Stripe-SDK%2020.52-635BFF?style=for-the-badge&logo=stripe&logoColor=white)](#payments-and-notifications)
[![License](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)

[Try the APKs](https://github.com/AshokMendonsa/freshcart-android-suite/releases/latest) · [Architecture](#architecture) · [Screenshots](#screenshots) · [Local Setup](#local-setup)

</div>

---

## Overview

FreshCart splits consumer, partner, and back-office workflows across two Android apps backed by Cloud Firestore, Firebase Realtime Database, Firebase Storage, and FCM:

1. **FreshCart Main App (`com.example.freshcart`)** — Handles customer browsing, category and meal-kit discovery, voice search, cart and coupon management, Stripe PaymentSheet checkout, live delivery tracking, VIP subscriptions, referrals, reviews, and support tickets. Vendor and delivery partner accounts signing into this app also get dedicated dashboard, inventory, order queue, and delivery map tabs.
2. **FreshCart Support App (`com.freshcart.admin`)** — An admin-only operations console gated to `admin` and `superadmin` roles. It manages incoming orders, driver assignment, live fleet maps, inventory edits, flash sales, promo banners, coupons, Stripe full/partial refunds, PDF tax invoices, and revenue reporting.
3. **Support Services** — A Node.js/Express microservice (`freshcart-email-server`) for delivery OTP and order status emails via Nodemailer, plus a minimal Python server (`StripeBackend`) for creating Stripe `PaymentIntent` records during local testing.

---

## Try It / Live Demo

Pre-built debug APKs for both Android applications are published on the [GitHub Releases](https://github.com/AshokMendonsa/freshcart-android-suite/releases/latest) page:

| Artifact | Package ID | Target | Download |
| :--- | :--- | :--- | :--- |
| `FreshCart-Main_v16.0_debug.apk` | `com.example.freshcart` | Customer, Vendor, Delivery | [Latest Release](https://github.com/AshokMendonsa/freshcart-android-suite/releases/latest) |
| `FreshCart-Support_v16.0_debug.apk` | `com.freshcart.admin` | Admin & Operations | [Latest Release](https://github.com/AshokMendonsa/freshcart-android-suite/releases/latest) |

> **Note:** Sideloaded release APKs require test Firebase credentials (`google-services.json`) when rebuilt from source. To inspect the email microservice locally, run `npm start` inside `freshcart-email-server/` and open `http://localhost:3000/` for the JSON health check.

---

## Screenshots

Captured from the Android Studio `Pixel_8` emulator running the current debug builds:

<table>
  <tr>
    <td align="center"><b>Splash</b></td>
    <td align="center"><b>Main Sign In</b></td>
    <td align="center"><b>Categories &amp; Meal Kits</b></td>
    <td align="center"><b>Cart Flow</b></td>
    <td align="center"><b>Admin Portal</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/main_splash.png" width="175" alt="FreshCart Splash"/></td>
    <td><img src="docs/screenshots/main_login.png" width="175" alt="FreshCart Sign In"/></td>
    <td><img src="docs/screenshots/main_categories.png" width="175" alt="Browse Categories"/></td>
    <td><img src="docs/screenshots/main_cart.png" width="175" alt="Cart Screen"/></td>
    <td><img src="docs/screenshots/support_login.png" width="175" alt="Admin Portal Login"/></td>
  </tr>
</table>

---

## Architecture

Both Android apps connect to the same Firebase project so order state, inventory counts, driver locations, and user presence stay consistent across devices without a custom polling layer.

```mermaid
flowchart LR
    subgraph ClientApp["FreshCart Main App (com.example.freshcart)"]
        Cust["Customer Flow"]
        Partner["Vendor & Driver Tabs"]
    end

    subgraph AdminApp["FreshCart Support App (com.freshcart.admin)"]
        Ops["Admin & Superadmin Console"]
    end

    subgraph Firebase["Shared Firebase Backend"]
        Auth["Firebase Auth + Credential Manager"]
        FS[("Cloud Firestore\n(users, products, orders, tickets)")]
        RTDB[("Realtime Database\n(presence & live tracking)")]
        FCM["Cloud Messaging (FCM)"]
    end

    subgraph Services["Companion Services"]
        Stripe["StripeBackend (Python)"]
        Email["freshcart-email-server (Node.js)"]
    end

    ClientApp --> Auth
    AdminApp --> Auth
    ClientApp <-->|Snapshot Listeners & Transactions| FS
    AdminApp <-->|Snapshot Listeners & Batch Writes| FS
    ClientApp <-->|onDisconnect Presence| RTDB
    AdminApp <-->|Live Fleet & Status| RTDB
    FCM --> ClientApp
    FCM --> AdminApp
    ClientApp --> Stripe
    ClientApp --> Email
```

### Key Engineering Decisions

- **Atomic Order & Stock Transactions (`KotlinOrderRepository`)** — Checkout runs inside a Firestore `runTransaction` block that reads every product document first, verifies stock availability, deducts quantities, and writes the order atomically to prevent overselling under concurrent checkouts.
- **Role-Based Routing & Tab Managers** — `HomeActivity` in `FreshCart_Main_app` delegates customer, vendor, and delivery views to dedicated Kotlin managers (`HomeHeaderManager`, `HomeUIManager`, `CategoriesTabManager`, `CartTabManager`, `VendorDashboardManager`, `DeliveryDashboardManager`) rather than packing all logic into one activity. `DashboardActivity` in `FreshCart_Support_app_firebase` enforces `admin` / `superadmin` verification at login and listens to `config/app_settings` for store-wide maintenance mode.
- **Presence & Battery-Aware Tracking** — `PerformanceApp` hooks into RTDB `/.info/connected`, registers `onDisconnect().setValue("offline")` before marking an agent active, and preserves explicit `"break"` states across reconnects. `DeliveryTrackingService` implements `DefaultLifecycleObserver` to switch between 5-second `PRIORITY_HIGH_ACCURACY` updates in the foreground and 30-second `PRIORITY_BALANCED_POWER_ACCURACY` updates (with a 10m minimum distance filter) in the background, alongside a periodic WorkManager `StatusSyncWorker`.
- **Memory & Listener Lifecycle Guards** — The admin app caps Firestore offline cache at 50 MB, sets Glide to `MemoryCategory.LOW`, configures RecyclerViews with fixed size and view cache tuning, and stores `ListenerRegistration` handles to detach listeners in `onDestroy` / `onDestroyView`.
- **QR Invoices & Analytics** — `InvoicePdfGenerator` renders downloadable PDF tax invoices with embedded ZXing QR codes, while `VisualDataAdminFragment` and `VendorRevenueChartView` chart live revenue and inventory breakdowns using MPAndroidChart and custom canvas drawing.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Android Core** | Java 17, Kotlin 1.9 (`1.9.23` / `1.9.22`), ViewBinding, Material Components `1.14.0`, AndroidX (`minSdk 23`, `targetSdk 36`) |
| **Firebase** | Firebase BoM `33.7.0` (Auth, Cloud Firestore, Realtime Database, Cloud Storage, Cloud Messaging, Analytics) |
| **Auth & Security** | Credential Manager Google Sign-In (`androidx.credentials:1.5.0`), Android BiometricPrompt (`androidx.biometric:1.1.0`) |
| **Payments** | Stripe Android SDK `20.52.0` (`PaymentSheet`), OkHttp `4.12.0`, Python `http.server` PaymentIntent endpoint |
| **Maps & Media** | Google Maps SDK `19.0.0`, Play Services Location `21.3.0`, OSMDroid `6.1.18`, Glide `4.16.0`, Lottie `6.4.0`, Shimmer `0.5.0` |
| **Charts, QR & Work** | MPAndroidChart `v3.1.0`, ZXing (`zxing-android-embedded:4.3.0`, `core:3.5.3`), WorkManager `2.9.1`, Coroutines `1.8.1` |
| **Email Service** | Node.js, Express `4.19.2`, Nodemailer `6.9.13`, `dotenv` |

---

## Repository Structure

```text
freshcart-android-suite/
├── FreshCart_Main_app/              # Customer, Vendor & Delivery Android client
│   ├── app/
│   │   ├── google-services.json.template
│   │   └── src/main/java/com/example/freshcart/
│   │       ├── activities/          # Splash, Login, Signup, Home, Catalog, Cart, Checkout
│   │       ├── adapters/            # RecyclerView & ViewPager2 adapters
│   │       ├── firebase/            # FirebaseManager & Java repositories
│   │       ├── models/              # Firestore/SQLite models
│   │       ├── repository/          # Transactional Kotlin repositories
│   │       ├── services/            # FCM & EmailNotificationService
│   │       ├── ui/                  # Customer, Vendor & Delivery UI managers
│   │       └── utils/               # StripePaymentManager, Cart, Session, PDF invoices
│   └── local.properties.example
├── FreshCart_Support_app_firebase/  # Admin & Operations Android console
│   ├── app/
│   │   ├── google-services.json.template
│   │   └── src/main/java/com/freshcart/admin/
│   │       ├── data/                # Admin Firestore models & operations
│   │       ├── features/            # Analytics, proximity matching & dispatch sandbox
│   │       ├── services/            # SupportMessagingService
│   │       ├── ui/                  # Admin, Auth, Common, Delivery & Vendor screens
│   │       └── utils/               # StripeRefundManager, StatusSyncWorker, InvoicePdfGenerator
│   └── local.properties.example
├── freshcart-email-server/          # Express + Nodemailer OTP & order email server
│   ├── .env.example
│   ├── package.json
│   └── server.js
├── StripeBackend/                   # Lightweight Python Stripe PaymentIntent endpoint
│   ├── .env.example
│   └── stripe_backend.py
├── docs/screenshots/                # Emulator screenshots used in this README
└── .github/workflows/ci.yml         # Automated Gradle, Node, and Python CI checks
```

---

## Local Setup

Sensitive configuration (`google-services.json`, `local.properties`, `.env`, and signing keystores) is excluded via `.gitignore`.

### 1. Android Apps (`FreshCart_Main_app` & `FreshCart_Support_app_firebase`)

1. Create a Firebase project and register two Android apps:
   - `com.example.freshcart` (Main App)
   - `com.freshcart.admin` (Support App)
2. Enable **Email/Password** and **Google** providers in Firebase Authentication, plus **Cloud Firestore**, **Realtime Database**, and **Cloud Storage**.
3. Place your downloaded `google-services.json` inside both `FreshCart_Main_app/app/` and `FreshCart_Support_app_firebase/app/` (use `google-services.json.template` as a schema reference).
4. Copy `local.properties.example` to `local.properties` in each Android project root and fill in your local SDK path and test keys:

   ```properties
   # FreshCart_Main_app/local.properties
   sdk.dir=/path/to/Android/Sdk
   STRIPE_PUBLISHABLE_KEY=pk_test_...
   STRIPE_SECRET_KEY=sk_test_...
   ```

   ```properties
   # FreshCart_Support_app_firebase/local.properties
   sdk.dir=/path/to/Android/Sdk
   STRIPE_SECRET_KEY=sk_test_...
   MAPS_API_KEY=your_google_maps_api_key
   ```

5. Build both debug APKs:

   ```bash
   cd FreshCart_Main_app && ./gradlew assembleDebug
   cd ../FreshCart_Support_app_firebase && ./gradlew assembleDebug
   ```

### 2. Payments and Notifications

#### Email Server (`freshcart-email-server`)

```bash
cd freshcart-email-server
cp .env.example .env   # Set EMAIL_USER, EMAIL_PASS, and optional SMTP_HOST
npm install
npm start
```

Endpoints: `GET /` (health check), `POST /send-email`, and `POST /send-otp`.

#### Stripe Test Backend (`StripeBackend`)

```bash
cd StripeBackend
export STRIPE_SECRET_KEY=sk_test_...
python stripe_backend.py
```

Listens on port `4242` (`POST /create-payment-intent`) and returns a `clientSecret` for Stripe `PaymentSheet`.

---

## License

Licensed under the [MIT License](LICENSE).
