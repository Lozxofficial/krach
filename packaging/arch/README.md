# Arch Linux package

`makepkg` builds the desktop app from this checkout and installs it into `/opt/krach-blocks`, with a
launcher on `PATH` and a desktop entry so it shows up in the application menu.

```sh
cd packaging/arch
makepkg -si
```

Requirements: `base-devel` and a JDK 17 or newer (`sudo pacman -S jdk-openjdk`). Everything else is
downloaded by Gradle on the first build.

The installed app carries its own Java runtime, so it keeps working if the system JDK changes or is
removed.

To remove it:

```sh
sudo pacman -R krach-blocks
```

Manjaro, EndeavourOS and the other Arch derivatives use the same steps.
