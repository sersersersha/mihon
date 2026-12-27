# Mihon Suite integration blueprint

This document is the implemented contract for connecting **ReleaseDeck** (`comic-release-hub`) and **Halftone** (Google AI Studio) to this Mihon Suite build.

## Identity

| Field | Value |
| --- | --- |
| App name | `Mihon Suite` |
| `applicationId` | `app.mihon.suite` |
| URI scheme | `mihonsuite` |
| ContentProvider authority | `app.mihon.suite.suite.provider` |
| Chapter-read broadcast | `app.mihon.suite.ACTION_CHAPTER_READ` |
| Stock Mihon package | `app.mihon` |

Debug and release builds of this fork both use `app.mihon.suite`, so they install beside stock Mihon (`app.mihon`) without replacing it. Nightly/FOSS/benchmark variants keep their existing suffixes on top of `app.mihon.suite`.

Existing Mihon intents are unchanged:

- Search: `android.intent.action.SEARCH`, `eu.kanade.tachiyomi.SEARCH`, Google search action
- Share: `android.intent.action.SEND` `text/plain` into `DeepLinkActivity`
- Backup restore: `.tachibk` `VIEW` intents
- Extension store: `mihon://extension-store` and `tachiyomi://add-repo`

Backup files from stock `app.mihon` restore into Mihon Suite. Extensions still load by the `tachiyomi.extension` feature flag, not by the host app id. Because the package name changed, Android treats Suite as a different app: export a backup from stock Mihon, then restore it in Suite. App data is not shared automatically.

## Deep links

Enable **Settings → Companion Suite → Enable mihonsuite:// deep links** (default on). Malformed URIs are ignored with a toast and never crash the app.

### `mihonsuite://open`

```
mihonsuite://open?title=<series>&issue=<num>&chapter=<num>&mode=<read|details>&source=<optional>&comicvine_id=<optional>&metron_id=<optional>
```

| Parameter | Required | Notes |
| --- | --- | --- |
| `title` | yes | Series title. Matching is case-insensitive and ignores punctuation, year tags such as `(2025)`, leading articles, and `Vol.` markers. Subtitles after `:` are treated as variants. |
| `issue` | no | Used when `chapter` is absent. Accepts `5`, `#5`, `005`, `Issue 5`, `Ch. 5`, `Chapter 5`, `5.1`. |
| `chapter` | no | Same matching rules as `issue`. Wins over `issue` when both are present. |
| `mode` | no | `read` (default) or `details`. |
| `source` | no | Accepted and ignored by this build. |
| `comicvine_id` | no | Accepted and ignored by this build. |
| `metron_id` | no | Accepted and ignored by this build. |

Behavior:

1. Exact library series + chapter match and `mode=read`: open the reader.
2. Series match but no exact chapter, or `mode=details`: open the series page. A toast explains a missing chapter fallback.
3. No library match: open global search pre-filled with `title`, with a toast.

### `mihonsuite://series`

```
mihonsuite://series?title=<series>
```

Opens the matching series page, or falls back to search.

### `mihonsuite://search`

```
mihonsuite://search?q=<query>&global=<true|false>
```

Opens Mihon's search screen pre-filled with `q`. `global` is accepted; both values currently open global search.

## Read-only ContentProvider

Authority: `app.mihon.suite.suite.provider`

The provider is **off by default**. Turn on **Allow Companion Suite Sync**. When it is off, every query returns an empty cursor. Inserts, updates, and deletes are no-ops. There is no signature permission, because ReleaseDeck, Halftone, and Mihon Suite are signed with different keys.

When Android reports a calling package, queries from packages outside the allowlist return an empty cursor. The default allowlist is the configured ReleaseDeck and Halftone package names, plus any extra packages entered in settings.

The provider never accepts raw SQL and never returns credentials, cookies, tokens, WebView data, API keys, or filesystem paths.

### `/series`

Optional query: `title`

| Column | Type | Meaning |
| --- | --- | --- |
| `series_id` | long | Local manga id |
| `title` | string | Series title |
| `in_library` | int `0/1` | Favorite/library flag |
| `source_name` | string | Source display name |
| `chapter_count` | int | Chapter count |
| `read_count` | int | Read chapter count |
| `downloaded_count` | int | Downloaded chapter count |
| `last_read_at` | long | Epoch millis, `0` if never read |

### `/chapters`

Optional query: `series_id`, `title`, `since` (epoch millis). `since` keeps chapters whose history `date_read` is `>= since`.

| Column | Type |
| --- | --- |
| `chapter_id` | long |
| `series_id` | long |
| `series_title` | string |
| `chapter_name` | string |
| `chapter_number` | string |
| `read` | int `0/1` |
| `last_page_read` | int |
| `date_read` | long epoch millis, `0` if unknown |
| `downloaded` | int `0/1` |

### `/status`

Required query: `title`. Optional: `issue` or `chapter`.

| Column | Type |
| --- | --- |
| `read` | int `0/1` |
| `last_page_read` | int |
| `downloaded` | int `0/1` |
| `in_library` | int `0/1` |
| `chapter_id` | long, `-1` if unmatched |
| `series_id` | long, `-1` if unmatched |

Example:

```
content://app.mihon.suite.suite.provider/status?title=Batman&issue=5
```

## Broadcast

Optional, off by default: **Notify companion apps when a chapter is marked read**.

- Action: `app.mihon.suite.ACTION_CHAPTER_READ`
- Target packages: configured ReleaseDeck and Halftone package names
- Extras:
  - `series_title` (`String`)
  - `chapter_name` (`String`)
  - `chapter_number` (`Double`)
  - `read` (`Boolean`, always `true`)
  - `last_page_read` (`Int`)
  - `timestamp` (`Long`, epoch millis)

Delivery is best-effort and wrapped in `try/catch`.

## Return-trip actions

When **Show return-trip actions** is on (default), the series overflow menu shows:

- **Track in Halftone** → `halftone://series?title=...`, then `ACTION_SEND` to the Halftone package
- **Check Releases in ReleaseDeck** → `releasedeck://series?title=...`, then launch the ReleaseDeck package

Missing companion apps produce a toast instead of a crash.

## `<queries>` for ReleaseDeck and Halftone

Add this to each companion app manifest so Android 11+ can see Mihon Suite:

```xml
<queries>
    <package android:name="app.mihon.suite" />
    <package android:name="app.mihon" />
    <provider android:authorities="app.mihon.suite.suite.provider" />
    <intent>
        <action android:name="android.intent.action.VIEW" />
        <data android:scheme="mihonsuite" />
    </intent>
</queries>
```

## ReleaseDeck Kotlin helpers

```kotlin
private const val SUITE_PACKAGE = "app.mihon.suite"
private const val STOCK_MIHON_PACKAGE = "app.mihon"
private const val SUITE_AUTHORITY = "app.mihon.suite.suite.provider"

fun openIssueInMihonSuite(
    context: Context,
    title: String,
    issue: String,
    mode: String = "read",
) {
    val suiteUri = Uri.parse(
        "mihonsuite://open?title=${Uri.encode(title)}&issue=${Uri.encode(issue)}&mode=${Uri.encode(mode)}",
    )
    val suiteIntent = Intent(Intent.ACTION_VIEW, suiteUri).setPackage(SUITE_PACKAGE)
    if (suiteIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(suiteIntent)
        return
    }

    val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("mihonsuite://search?q=${Uri.encode(title)}"))
        .setPackage(SUITE_PACKAGE)
    if (searchIntent.resolveActivity(context.packageManager) != null) {
        context.startActivity(searchIntent)
        return
    }

    val stockSearch = Intent(Intent.ACTION_SEARCH).setPackage(STOCK_MIHON_PACKAGE)
        .putExtra(SearchManager.QUERY, title)
    if (stockSearch.resolveActivity(context.packageManager) != null) {
        context.startActivity(stockSearch)
        return
    }

    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://mihon.app")),
    )
}

data class SuiteIssueStatus(
    val inLibrary: Boolean,
    val read: Boolean,
    val downloaded: Boolean,
    val lastPageRead: Int,
    val chapterId: Long,
    val seriesId: Long,
)

fun queryIssueStatus(context: Context, title: String, issue: String): SuiteIssueStatus? {
    val uri = Uri.parse(
        "content://$SUITE_AUTHORITY/status?title=${Uri.encode(title)}&issue=${Uri.encode(issue)}",
    )
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        fun flag(column: String) = cursor.getInt(cursor.getColumnIndexOrThrow(column)) == 1
        return SuiteIssueStatus(
            inLibrary = flag("in_library"),
            read = flag("read"),
            downloaded = flag("downloaded"),
            lastPageRead = cursor.getInt(cursor.getColumnIndexOrThrow("last_page_read")),
            chapterId = cursor.getLong(cursor.getColumnIndexOrThrow("chapter_id")),
            seriesId = cursor.getLong(cursor.getColumnIndexOrThrow("series_id")),
        )
    }
    return null
}
```

`queryIssueStatus` returns `null` when Companion Suite Sync is off or the provider is unavailable.

## Halftone prompt and snippet (Google AI Studio)

Use this prompt in Halftone:

> Add Mihon Suite support. Package `app.mihon.suite`, scheme `mihonsuite`, provider `app.mihon.suite.suite.provider`. From a reading-order item, open `mihonsuite://open?title=<series>&issue=<issue>&mode=read`. If that series is missing, Suite falls back to search. After resume, query `/chapters?since=<lastSyncEpochMs>` and mark matching reading-order issues read when `read=1`. Keep a fallback to stock Mihon search if Suite is not installed. Add the queries block for `app.mihon.suite`, `mihonsuite`, and the provider authority.

```kotlin
fun openNextUnreadInMihonSuite(context: Context, seriesTitle: String, issue: String) {
    val uri = Uri.parse(
        "mihonsuite://open?title=${Uri.encode(seriesTitle)}&issue=${Uri.encode(issue)}&mode=read",
    )
    val intent = Intent(Intent.ACTION_VIEW, uri).setPackage("app.mihon.suite")
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        context.startActivity(
            Intent(Intent.ACTION_SEARCH)
                .setPackage("app.mihon")
                .putExtra(SearchManager.QUERY, seriesTitle),
        )
    }
}

fun readChaptersSince(context: Context, sinceEpochMs: Long): List<Pair<String, String>> {
    val uri = Uri.parse("content://app.mihon.suite.suite.provider/chapters?since=$sinceEpochMs")
    val readIssues = mutableListOf<Pair<String, String>>()
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val titleIdx = cursor.getColumnIndexOrThrow("series_title")
        val numberIdx = cursor.getColumnIndexOrThrow("chapter_number")
        val nameIdx = cursor.getColumnIndexOrThrow("chapter_name")
        val readIdx = cursor.getColumnIndexOrThrow("read")
        while (cursor.moveToNext()) {
            if (cursor.getInt(readIdx) != 1) continue
            val issue = cursor.getString(numberIdx).ifBlank { cursor.getString(nameIdx) }
            readIssues += cursor.getString(titleIdx) to issue
        }
    }
    return readIssues
}
```

Halftone should treat `readChaptersSince` as empty when the user has not enabled Companion Suite Sync.

## Backup migration from stock Mihon

1. In stock Mihon (`app.mihon`), create a backup (`.tachibk`).
2. Install Mihon Suite (`app.mihon.suite`) beside stock Mihon.
3. Open Suite, restore that backup, and reinstall the same extensions if Android did not keep them visible to the new package.
4. Downloaded chapter files live in the storage location configured in each app. If both apps use the same folder, Suite can reuse existing downloads after restore.

Suite does not read stock Mihon's private app data directory.

## CI debug APKs

The `Suite debug APK` workflow runs `./gradlew testDebugUnitTest` and `./gradlew assembleDebug`, uploads `app-universal-debug.apk`, and on pushes to `main` updates the `latest-debug` GitHub Release.

CI debug builds use a generated debug keystore unless a base64 keystore secret is later configured for seamless in-place updates. If the signing key changes between downloads, uninstall the previous Suite debug build before installing the new APK.

Release CI (`./gradlew assembleRelease -Pdist=ci`) enables Firebase telemetry, so `app/google-services.json` lists `app.mihon.suite` and `app.mihon.suite.debug`. Those entries reuse the upstream Mihon Firebase project IDs only so the Google Services plugin can generate resources. Crashlytics for this package is not registered in that Firebase project.
