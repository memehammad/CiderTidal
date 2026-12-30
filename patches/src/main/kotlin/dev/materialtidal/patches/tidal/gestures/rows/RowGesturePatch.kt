package dev.materialtidal.patches.tidal.gestures.rows

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.p0Register
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import dev.materialtidal.patches.shared.EXTENSION_PATH

private const val ROW_GESTURE_CLASS = "Ldev/materialtidal/extension/tidal/gestures/RowGesture;"
private const val SLOP_DETECTOR = "Landroidx/compose/foundation/gestures/TouchSlopDetector;"
private const val ORIENTATION = "Landroidx/compose/foundation/gestures/Orientation;"
private const val RECYCLER_VIEW = "Landroidx/recyclerview/widget/RecyclerView;"

/** Keeps sideways rows from taking a swipe that is meant to scroll the page. */
internal val rowGesturePatch = patch(
    description = "Sideways rows only take the finger when it clearly moves sideways.",
) {
    extendWith(EXTENSION_PATH)

    execute {
        // 1. Compose (Home, Explore): all drag detection goes through TouchSlopDetector.
        mutableClassDefBy(SLOP_DETECTOR).methods
            .single { it.name.startsWith("addPointerInputChange") }.let { m ->
                val self = m.p0Register
                val slop = self + 2
                val compare = m.instructions.indexOfFirst { it.opcode == Opcode.CMPL_FLOAT }
                val store = m.instructions.indexOfFirst { it.opcode == Opcode.IPUT_WIDE }
                if (self < 4 || store < 0 || compare < store) {
                    throw PatchException("Unexpected shape of TouchSlopDetector.addPointerInputChange")
                }
                val passed = (m.getInstruction(compare) as OneRegisterInstruction).registerA
                // The total offset stays in this pair until the end; the other pair is free by then.
                val total = (m.getInstruction(store) as TwoRegisterInstruction).registerA
                val free = if (total == 0) 2 else 0
                m.addInstructions(
                    compare + 1,
                    """
                        iget-object v$free, v$self, $SLOP_DETECTOR->orientation:$ORIENTATION
                        invoke-static { v$passed, v$free, v$total, v${total + 1} }, $ROW_GESTURE_CLASS->composePassed(ILjava/lang/Object;J)I
                        move-result v$passed
                    """,
                )
                m.addInstructions(
                    0,
                    """
                        iget-object v0, v$self, $SLOP_DETECTOR->orientation:$ORIENTATION
                        invoke-static { v0, v$slop }, $ROW_GESTURE_CLASS->composeSlop(Ljava/lang/Object;F)F
                        move-result v$slop
                    """,
                )
            }

        // 2. RecyclerView (album, artist and playlist pages): the first of the two slop reads in each
        //    method is the sideways one. The registers next to it hold the distances moved.
        val list = mutableClassDefBy(RECYCLER_VIEW)
        for (name in listOf("onInterceptTouchEvent", "onTouchEvent")) {
            val m = list.methods.single { it.name == name }
            val reads = m.instructions.withIndex().filter { (_, insn) ->
                insn.opcode == Opcode.IGET &&
                    ((insn as ReferenceInstruction).reference as FieldReference).name == "mTouchSlop"
            }.map { it.index }
            if (reads.size != 2) throw PatchException("Expected two slop reads in RecyclerView.$name")

            val slop = (m.getInstruction(reads[0]) as OneRegisterInstruction).registerA
            // The two distances are the results of the last two subtractions before the first read.
            val moved = m.instructions.take(reads[0])
                .filter { it.opcode == Opcode.SUB_INT || it.opcode == Opcode.SUB_INT_2ADDR }
                .takeLast(2).map { (it as OneRegisterInstruction).registerA }
            // onInterceptTouchEvent has already replaced the sideways distance by its absolute value.
            val dx = if (name == "onInterceptTouchEvent") {
                (m.getInstruction(reads[0] - 1) as OneRegisterInstruction).registerA
            } else {
                moved[0]
            }
            m.addInstructions(
                reads[0] + 1,
                """
                    invoke-static { v$dx, v${moved[1]}, v$slop }, $ROW_GESTURE_CLASS->listSlop(III)I
                    move-result v$slop
                """,
            )
        }
    }
}
