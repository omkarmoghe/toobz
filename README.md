# Toobz

An Android TV browser proof of concept using GeckoView and uBlock Origin. The
current spike opens YouTube's normal homepage with the native search field
focused, and tries to install the bundled extension. A remote-pointer mode maps
D-pad movement and Select/OK clicks onto the page without replacing YouTube's
player.

## Phase 0 versions

- GeckoView stable: `162.0.20261218144139` from Mozilla's Maven repository.
- uBlock Origin: official signed Firefox XPI `1.78.2`, bundled in app assets.
- Minimum Android API: 26, required by this GeckoView release.

The uBlock manifest's declared Gecko minimum is 128.0. This does not establish
that all of uBlock Origin's WebExtension APIs work in GeckoView; that remains a
physical-device spike result.

See [DEVICE_TESTING.md](DEVICE_TESTING.md) for build/install commands and the
physical TV test procedure.
