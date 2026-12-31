package com.chimeragaming.thorboot

/**
 * The AYN logo is a plain picture in its own partition, shown before Android starts.
 *
 * This is the only part of ThorBoot that changes a partition, so it only acts when the whole
 * partition matches a version it knows, and it keeps a checked copy of the original first.
 */
object LogoScripts {
    private const val PARTITION = "/dev/block/by-name/splash"
    private const val DIR = "/data/adb/thorboot"
    private const val BACKUP = "$DIR/logo-stock.img"
    private const val WORK = "$DIR/logo-black.img"
    private const val STOCK = "ecdcb1ddbd99a8edf550753645f77a3d0b2a3aaf938d453e9aead0d6581082e7"
    private const val BLACK = "487f3fd07d758cb51e208100533769ec7512e41444019aa7d6d4c7368d860a26"

    // The picture starts four 4096-byte blocks in and ends inside block 2029.
    private const val BLOCKS = "bs=4096 skip=4 seek=4 count=2026 conv=notrunc"
    private const val HEADER_END = 16384 + 54
    private const val PIXELS = 8294402

    private val digest = """
        digest() { sha256sum "${'$'}1" | cut -d' ' -f1; }
    """.trimIndent()

    val read = """
        $digest
        case "${'$'}(digest $PARTITION)" in
          $STOCK) echo logo=stock ;;
          $BLACK) echo logo=hidden ;;
          *) echo logo=unknown ;;
        esac
    """.trimIndent()

    val hide = """
        $digest
        [ "${'$'}(digest $PARTITION)" = $BLACK ] && exit 0
        [ "${'$'}(digest $PARTITION)" = $STOCK ] || { echo "this logo version is not known"; exit 1; }
        mkdir -p $DIR && chmod 700 $DIR || exit 1
        [ -f $BACKUP ] && [ "${'$'}(digest $BACKUP)" = $STOCK ] || dd if=$PARTITION of=$BACKUP bs=1048576 2>/dev/null
        sync
        [ "${'$'}(digest $BACKUP)" = $STOCK ] || { echo "the logo could not be backed up"; exit 1; }
        { head -c $HEADER_END $BACKUP; head -c $PIXELS /dev/zero; tail -c +${HEADER_END + PIXELS + 1} $BACKUP; } > $WORK
        [ "${'$'}(digest $WORK)" = $BLACK ] || { rm -f $WORK; echo "the black picture could not be made"; exit 1; }
        dd if=$WORK of=$PARTITION $BLOCKS 2>/dev/null
        sync
        echo 3 > /proc/sys/vm/drop_caches
        rm -f $WORK
        [ "${'$'}(digest $PARTITION)" = $BLACK ] && exit 0
        dd if=$BACKUP of=$PARTITION $BLOCKS 2>/dev/null
        sync
        echo "the logo could not be changed, so the original was put back"
        exit 1
    """.trimIndent()

    val restore = """
        $digest
        [ "${'$'}(digest $PARTITION)" = $STOCK ] && exit 0
        [ "${'$'}(digest $PARTITION)" = $BLACK ] || { echo "this logo version is not known"; exit 1; }
        [ "${'$'}(digest $BACKUP)" = $STOCK ] || { echo "the saved logo is missing or damaged"; exit 1; }
        dd if=$BACKUP of=$PARTITION $BLOCKS 2>/dev/null
        sync
        echo 3 > /proc/sys/vm/drop_caches
        [ "${'$'}(digest $PARTITION)" = $STOCK ] || { echo "the logo could not be put back"; exit 1; }
    """.trimIndent()
}
