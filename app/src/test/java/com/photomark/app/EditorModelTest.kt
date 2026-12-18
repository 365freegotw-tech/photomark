package com.photomark.app

import org.junit.Assert.*
import org.junit.Test

class EditorModelTest {
    @Test fun emptyHistoryDoesNotMove() { val h=History(0); assertEquals(0,h.undo()); assertEquals(0,h.redo()); assertFalse(h.canUndo); assertFalse(h.canRedo) }
    @Test fun undoRedoRetainsOrder() { val h=History("original"); h.commit("pen"); h.commit("text"); assertEquals("pen",h.undo()); assertEquals("original",h.undo()); assertEquals("pen",h.redo()); assertEquals("text",h.redo()); assertFalse(h.canRedo) }
    @Test fun branchingDiscardsRedo() { val h=History(0); h.commit(1); h.commit(2); h.undo(); h.commit(3); assertFalse(h.canRedo); assertEquals(3,h.current); assertEquals(1,h.undo()) }
    @Test fun unchangedCommitKeepsRedo() { val h=History(1); h.commit(2); h.undo(); h.commit(1); assertTrue(h.canRedo) }
    @Test fun undoRestoresNumberAndMarksTogether() { data class S(val marks: List<String>,val next: Int); val h=History(S(emptyList(),1)); repeat(3) { h.commit(S(h.current.marks+SequenceLabel.label(h.current.next),h.current.next+1)) }; h.undo(); assertEquals(3,h.current.next); assertEquals(listOf("①","②"),h.current.marks); h.redo(); assertEquals(4,h.current.next) }
    @Test fun sequenceCrossesUnicodeBlocks() { assertEquals("①",SequenceLabel.label(1)); assertEquals("⑳",SequenceLabel.label(20)); assertEquals("㉑",SequenceLabel.label(21)); assertEquals("㉟",SequenceLabel.label(35)); assertEquals("㊱",SequenceLabel.label(36)); assertEquals("㊿",SequenceLabel.label(50)); assertEquals("(51)",SequenceLabel.label(51)) }
    @Test fun sequenceIsUniqueForHundredLabels() { assertEquals(100,(1..100).map(SequenceLabel::label).toSet().size) }
    @Test fun coordinatesInvertPanAndZoom() { val p=Geometry.imagePoint(Point(640f,380f),2f,Point(40f,-20f)); assertEquals(300f,p.x,0.001f); assertEquals(200f,p.y,0.001f) }
    @Test fun textLocalCoordinatesInvertRotationAndScale() { val p=Geometry.localPoint(Point(100f,140f),Point(100f,100f),2f,90f); assertEquals(20f,p.x,0.001f); assertEquals(0f,p.y,0.001f) }
    @Test fun landscapeSquareCropIsCenteredAndBounded() { assertEquals(Box(500f,0f,3500f,3000f),Geometry.cropBox(4000f,3000f,1f)) }
    @Test fun portraitCropKeepsRatio() { val b=Geometry.cropBox(3000f,4000f,16f/9); assertEquals(16f/9,b.width/b.height,0.001f); assertTrue(b.left>=0 && b.top>=0 && b.right<=3000 && b.bottom<=4000) }
    @Test fun freeCropKeepsAllPixels() { assertEquals(Box(0f,0f,4032f,3024f),Geometry.cropBox(4032f,3024f,0f)) }
    @Test fun segmentHitHandlesEndpointsAndDegenerateStroke() { assertEquals(3f,Geometry.segmentDistance(Point(4f,3f),Point(0f,0f),Point(10f,0f)),0.001f); assertEquals(5f,Geometry.segmentDistance(Point(13f,4f),Point(0f,0f),Point(10f,0f)),0.001f); assertEquals(5f,Geometry.segmentDistance(Point(3f,4f),Point(0f,0f),Point(0f,0f)),0.001f) }
    @Test fun historyHasNoSilentTruncation() { val h=History(0); repeat(150) { h.commit(it+1) }; repeat(150) { h.undo() }; assertEquals(0,h.current); repeat(150) { h.redo() }; assertEquals(150,h.current) }
}
