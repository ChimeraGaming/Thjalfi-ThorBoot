package com.chimeragaming.thorboot

object Scripts {
    // The boot animation service runs as its own user and cannot read app storage.
    private const val DIR = "/data/local/thorboot"
    const val ANIMATION = "$DIR/bootanimation.zip"
    private const val MODULE = "/data/adb/modules/thorboot"
    private const val PROPERTY = "persist.sys.customanim.boot"

    val readState = """
        echo "boot_id=${'$'}(cat /proc/sys/kernel/random/boot_id)"
        echo "model=${'$'}(getprop ro.product.model)"
        echo "firmware=${'$'}(getprop ro.build.display.id | cut -d_ -f2)"
        echo "sdk=${'$'}(getprop ro.build.version.sdk)"
        echo "animation=${'$'}(getprop $PROPERTY)"
        [ -f $MODULE/system.prop ] && [ ! -f $MODULE/disable ] && echo fix=1
        [ -f $MODULE/guard_tripped ] && echo guard=1
        for m in /data/adb/modules/*; do
          [ -f ${'$'}m/system/product/media/bootanimation.zip ] && [ ! -f ${'$'}m/disable ] && echo other=1
        done
        echo "boot_ms=${'$'}(logcat -b events -d -s wm_boot_animation_done | sed -n 's/.*wm_boot_animation_done: *//p' | tail -1)"
        exit 0
    """.trimIndent()

    fun skipAnimation(source: String) = """
        set -e
        mkdir -p $DIR
        chmod 755 $DIR
        cp '$source' $ANIMATION.new
        chmod 644 $ANIMATION.new
        mv $ANIMATION.new $ANIMATION
        setprop $PROPERTY $ANIMATION
        [ "${'$'}(getprop $PROPERTY)" = $ANIMATION ]
    """.trimIndent()

    // Only clears the setting when it is ours, so another tool's animation is left alone.
    val stockAnimation = """
        if [ "${'$'}(getprop $PROPERTY)" = $ANIMATION ]; then
          resetprop -p --delete $PROPERTY || exit 1
        fi
        rm -f $ANIMATION
        rmdir $DIR 2>/dev/null
        [ "${'$'}(getprop $PROPERTY)" != $ANIMATION ]
    """.trimIndent()

    /*
     * The firmware picks the graphics driver after the display service has already started.
     * The service then crashes, and Android waits five seconds before trying again.
     * These are the values the firmware sets for itself moments later.
     */
    val installFix = """
        set -e
        [ "${'$'}(getprop ro.hardware.egl)" = adreno ] || { echo "unexpected graphics driver"; exit 1; }
        rm -f $MODULE/system.prop
        mkdir -p $MODULE
        cat > $MODULE/module.prop <<'EOF'
        id=thorboot
        name=ThorBoot display fix
        version=1
        versionCode=1
        author=ChimeraGaming
        description=Selects the graphics driver before the display service starts. Managed by the ThorBoot app.
        EOF
        cat > $MODULE/post-fs-data.sh <<'EOF'
        MODDIR=${'$'}{0%/*}
        n=${'$'}(cat ${'$'}MODDIR/unfinished 2>/dev/null || echo 0)
        if [ "${'$'}n" -ge 2 ]; then
          touch ${'$'}MODDIR/disable ${'$'}MODDIR/guard_tripped
        else
          echo ${'$'}((n + 1)) > ${'$'}MODDIR/unfinished
        fi
        EOF
        cat > $MODULE/service.sh <<'EOF'
        MODDIR=${'$'}{0%/*}
        until [ "${'$'}(getprop sys.boot_completed)" = 1 ]; do sleep 1; done
        rm -f ${'$'}MODDIR/unfinished
        EOF
        rm -f $MODULE/disable $MODULE/remove $MODULE/unfinished $MODULE/guard_tripped
        chmod 755 $MODULE
        chmod 644 $MODULE/module.prop $MODULE/post-fs-data.sh $MODULE/service.sh
        cat > $MODULE/system.prop <<'EOF'
        ro.hardware.egl=adreno
        ro.hardware.vulkan=adreno
        ro.opengles.version=196610
        vendor.gralloc.disable_ubwc=0
        vendor.display.gpu_rendering=true
        EOF
        chmod 644 $MODULE/system.prop
    """.trimIndent()

    val removeFix = """
        rm -rf $MODULE
        [ ! -e $MODULE ]
    """.trimIndent()

    const val RESTART = "svc power reboot || reboot"
}
