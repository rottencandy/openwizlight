# OpenWiZLight

An Android app for controlling [WiZ](https://www.wizconnected.com/) smart lights over the local network. Talks to the devices directly, no cloud account needed.

The device must be on the same Wi-Fi network as the lights.

Disclaimer: OpenWiZLight is an independent project. It is not affiliated with, endorsed by or sponsored by Signify or WiZ. WiZ is a trademark of Signify Holding.

## Signing key

Lights on newer firmware only accept commands signed with your home's key. The app shows a "Set up" prompt when it finds such a light; to get the key:

1. In the WiZ app, open **Settings › Security**.
2. Turn on **Allow local**, then tap the button that appears to generate a key.
3. Copy the key (32 hex characters) and paste it into OpenWiZLight's signing key screen (the key icon on the device list).

The key is stored only on your phone. If lights reject it, check that it was generated for the home the lights belong to, and that your phone sets its date and time automatically: lights reject commands whose time is off by more than about a minute.

## Building

You need [Nix](https://nixos.org/) with flakes enabled. The flake provides the JDK, Gradle and Android SDK.

## Credits

The protocol implementation is based on [pywizlight](https://github.com/sbidy/pywizlight).
