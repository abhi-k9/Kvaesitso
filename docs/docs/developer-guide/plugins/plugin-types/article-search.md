# Article search provider

Article providers add dictionary entries and other reference material to the launcher's Articles
category. This provider is available in this fork's `:plugins:sdk` module starting with
`2.4.0-fork.1`. Build against the SDK and `:core:shared` from the same revision. Older launchers
ignore an authority that reports the new `ArticleSearch` type.

Extend `de.mm20.launcher2.sdk.articles.ArticleProvider` and register it as a plugin content provider
in the manifest. The base class handles discovery, caller permission checks, cancellation and
serialization. See [Get started](../get-started.md) for the manifest declaration.

Implement these methods:

```kt
override suspend fun search(query: String, params: SearchParams): List<Article>
override suspend fun get(id: String, params: GetParams): Article?
```

Each `Article` has a stable provider-local `id`, a `title`, a short plain-text `excerpt`, a
human-readable `source`, and an Android `uri` that opens the full entry with `ACTION_VIEW`.
The launcher escapes the excerpt for display and uses the source as the card subtitle.
Results from different authorities have separate identities.

Search receives the launcher's language and the user's `allowNetwork` choice. Answer from local
data when the latter is false. Keep the result list and excerpts small enough for an Android
content-provider query.

The launcher stores pinned articles by authority and ID. Implement `get` as a fast local
lookup. Return `null` when an entry is gone and throw on a temporary failure so the launcher
can retain the pin. The included Offline Dictionary plugin uses the dictionary UUID and reference
index to restore the same entry after restart or reimport.
