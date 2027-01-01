package com.chimeragaming.thorboot

/** Installs a separate animation for the bottom screen, played by [BottomPlayer]. */
object BottomScripts {
    // Kept apart from the top animation, whose folder is cleared whenever it changes.
    const val DIR = "/data/local/thorboot-bottom"
    private const val MODULE = "/data/adb/modules/thorboot_bottom"

    val read = """
        if [ -f $MODULE/service.sh ] && [ ! -f $MODULE/disable ]; then
          for f in $DIR/*.zip; do [ -f "${'$'}f" ] && echo "bottom=${'$'}{f##*/}"; done
        fi
    """.trimIndent()

    // The player runs from its own copy of the app, so updating ThorBoot cannot break the next start.
    fun use(source: String, name: String, app: String) = """
        set -e
        mkdir -p $DIR $MODULE
        chmod 700 $DIR
        cp '$source' $DIR/$name.new
        cp '$app' $DIR/player.apk.new
        mv $DIR/player.apk.new $DIR/player.apk
        mv $DIR/$name.new $DIR/$name
        for f in $DIR/*.zip; do
          [ "${'$'}f" = $DIR/$name ] || rm -f "${'$'}f"
        done
        cat > $MODULE/module.prop <<'EOF'
        id=thorboot_bottom
        name=ThorBoot bottom screen
        version=1
        versionCode=1
        author=ChimeraGaming
        description=Plays a separate startup animation on the bottom screen. Managed by the ThorBoot app.
        EOF
        cat > $MODULE/service.sh <<'EOF'
        CLASSPATH=$DIR/player.apk app_process /system/bin ${BottomPlayer::class.java.name} $DIR/$name >/dev/null 2>&1 &
        EOF
        rm -f $MODULE/disable $MODULE/remove
        chmod 755 $MODULE
        chmod 644 $MODULE/module.prop $MODULE/service.sh
    """.trimIndent()

    // Fast Boot and the stock animation keep their own length.
    fun matchLengths(app: String) = """
        top="${'$'}(getprop ${Scripts.PROPERTY})"
        case "${'$'}top" in
          */${Scripts.BLANK}) exit 0 ;;
          ${Scripts.DIR}/*) ;;
          *) exit 0 ;;
        esac
        [ -f "${'$'}top" ] || exit 0
        bottom=
        for f in $DIR/*.zip; do [ -f "${'$'}f" ] && bottom="${'$'}f"; done
        CLASSPATH='$app' app_process /system/bin ${Lengths::class.java.name} "${'$'}top" ${'$'}bottom
    """.trimIndent()

    val remove = """
        rm -rf $MODULE $DIR
        [ ! -e $MODULE ]
    """.trimIndent()
}
