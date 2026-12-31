UpgradeSMP (Paper 1.21.11, Java 21)

BAUEN:  Ordner in IntelliJ öffnen -> Maven -> package   (oder: mvn package)
        Die JAR liegt dann in target/ -> nach plugins/ kopieren.
PACK:   UpgradeSMP-ResourcePack.zip beim Client in resourcepacks/ legen
        oder hochladen und in config.yml url + sha1 eintragen.

Spieler: /lvl, /ability, Schild-Fähigkeit: Schleichen + F
Admin:   /usmp admin
         /usmp enchant <name> <max|off>
         /usmp limit <item> <anzahl|off>
         /usmp ban|unban <item>
         /usmp list | reload
         /usmp setlevel <spieler> <speed|strength|regen|free> <zahl>
         /usmp ability <spieler> <sword|axe|bow|shield|armor>
         /usmp item <spieler> [anzahl]
