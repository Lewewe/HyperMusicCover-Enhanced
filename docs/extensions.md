# Writing an HMC-E extension

An extension is its own APK and LSPosed module. It does one job HMC-E does not do, and you set it up from HMC-E's **Extensions** page, so it needs no settings screen of its own.

[HyperCanvas](https://github.com/Lewewe/HyperCanvas), [HyperImmersive](https://github.com/Lewewe/HyperImmersive) and [HyperRear](https://github.com/Lewewe/HyperRear) are the working examples. This page is about that kind: an extension that runs in its own process and hooks what it needs.

Extensions that are loaded into System UI (as [HyperStanza](https://github.com/puhboo/HyperStanza) is) are not open to new authors: each one needs its own API in HMC-E.

## Before you start

Open an [issue](https://github.com/Lewewe/HyperMusicCover-Enhanced/issues) first: say what it does, which apps it hooks and what it needs from HMC-E. An extension is listed only if:

- its source is public, under a licence compatible with [AGPL-3.0](../LICENSE);
- its releases are signed with your own key, and you give us that certificate's SHA-256;
- it hooks only the scopes it names, and does nothing when HMC-E is absent.

## The module

A standard LSPosed module on the modern API (`minApiVersion=102`), with a fixed `scope.list`. Its manifest exports one provider, `<package>.bridge`, and hides any launcher icon.

```xml
<queries>
    <package android:name="top.yzc26623.HMCEnhanced" />
</queries>
<application android:label="HyperExample">
    <provider
        android:name=".Bridge"
        android:authorities="com.example.HyperExample.bridge"
        android:exported="true" />
</application>
```

**Check the caller.** The provider is exported, so answer only HMC-E (`top.yzc26623.HMCEnhanced`) and check its signing certificate with `PackageManager.hasSigningCertificate`. Ask for HMC-E's certificate SHA-256 in your issue. The Lewewe extensions use a signature permission instead, which only works for APKs signed with HMC-E's key.

Also answer `wake` for root (uid 0): HMC-E uses it to start your process when HyperOS blocks a cold start. An optional invisible, self-closing activity lets it do the same without root.

## The bridge

HMC-E talks to you through `ContentResolver.call`. Return `null` for a caller you don't trust or a method you don't know.

| Method | Extras | Returns |
| --- | --- | --- |
| `query` | | your state |
| `configure` | the keys being changed | your state |
| `schema` | `locale` (String) | your settings page |
| `requestScopes` | | your state |

The state is a `Bundle`:

| Key | Type | Meaning |
| --- | --- | --- |
| `installed` | Boolean | always `true` |
| `setupProtocol` | Int | `1` |
| `version` | String | your `versionName` |
| `scopeState` | String | `enable-module`, `request-scopes`, `awaiting-approval`, `approval-failed` or `ready` |
| `scopesGranted` | Boolean | `scopeState` is `ready` |
| `hookActive` | Boolean | your hook answered from the app it runs in |
| `hookProblem` | String | why it stayed out on purpose, e.g. `crashed` |
| your settings | | one entry per `key` in the schema |

Clamp every value you take in `configure`.

## The settings page

`schema` returns `groups`, a list of Bundles `{tab?, title?, items}`. HMC-E draws them, so a new setting needs no HMC-E release. Groups with a `tab` are shown under a tab row, one tab per label.

Every item has a `type`; most have a `key`, `title` and `summary`. Send the strings already in the `locale` asked for.

| `type` | Value | Extra fields |
| --- | --- | --- |
| `switch` | Boolean | |
| `choice` | Int (index) | `choices` (String list) |
| `slider` | Int | `min`, `max`, `detent`, `unit` |
| `time` | Int, seconds; 0 means never | `min`, `max`, `warning` |
| `multi` | String list | `values`, `choices`, `all`, `done`, `empty` |
| `action` | | `method`, called on your provider |
| `text` | | `text`, formatted with the key's value |

Optional on any item: `requires` (a String or String array; `key` means that switch is on, `key=N` that the Int is N), `locked` (greyed out) and `restartHost` (your hooked app is restarted after a change).

```kotlin
fun item(type: String, key: String, title: String) = Bundle().apply {
    putString("type", type); putString("key", key); putString("title", title)
}
val group = Bundle().apply {
    putParcelableArrayList("items", arrayListOf(item("switch", "enabled", "Turn it on")))
}
return Bundle().apply { putParcelableArrayList("groups", arrayListOf(group)) }
```

The exact reading of each field is in [`ExtensionSchema.kt`](../app/src/main/java/com/os4/musiccover/ui/screen/extensions/ExtensionSchema.kt).

## Releases

HMC-E downloads and updates the APK from your GitHub releases:

- the tag is `v<version>`, and the APK asset is named `<Name>-<version>.apk`;
- a `-alpha` or `-beta` suffix on the version sets the label on the card;
- prereleases count, and the release notes are what the **Changelog** button shows. Write them in English and 简体中文.

## Lyrics, visualizer and backdrop

HMC-E can send the current lyric, the visualizer's levels and the lock screen backdrop (`op extspectrum`, see [`ExtensionSpectrum.kt`](../app/src/main/java/com/os4/musiccover/ExtensionSpectrum.kt)). Today this is served only to the extensions signed with HMC-E's key. If yours needs it, say so in your issue.

## The pull request to HMC-E

The settings page is drawn from your schema, but the card is still code. Copy the HyperRear files and change:

1. `updater/HyperCanvasRelease.kt`: an `ExtensionRelease` with your package, repository, owner and `pinnedSigner`.
2. A bridge object like `HyperRearBridge.kt`.
3. A card and page like `ui/screen/extensions/HyperRearExtension.kt`.
4. `ui/screen/extensions/ExtensionsPage.kt`: add the card, including its search filter.
5. `AndroidManifest.xml`: your package under `<queries>`.
6. Strings in `values`, `values-en` and `values-zh` (`values-vi` if you can), and a fallback icon.
