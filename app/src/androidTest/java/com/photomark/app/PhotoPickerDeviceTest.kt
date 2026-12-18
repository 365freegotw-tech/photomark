package com.photomark.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoPickerDeviceTest {
    @Test fun android13AndNewerPreferNativePhotoPickerWithoutStoragePermission() {
        for (sdk in listOf(33,34,35,36)) {
            val seen=mutableListOf<Intent>()
            assertTrue(PhotoPicker.launch(sdk) { seen.add(it) })
            assertEquals(1,seen.size)
            assertEquals(MediaStore.ACTION_PICK_IMAGES,seen.single().action)
            assertEquals("image/*",seen.single().type)
            assertNull(seen.single().data)
        }
    }
    @Test fun android10Through12StartWithExternalImageGallery() {
        for(sdk in 29..32) {
            val seen=mutableListOf<Intent>()
            assertTrue(PhotoPicker.launch(sdk) { seen.add(it) })
            assertEquals(Intent.ACTION_PICK,seen.single().action)
            assertEquals(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,seen.single().data)
            assertEquals("image/*",seen.single().type)
        }
    }
    @Test fun missingNativePickerFallsBackToGalleryThenDocuments() {
        val seen=mutableListOf<Intent>()
        assertTrue(PhotoPicker.launch(34) {
            seen.add(it)
            if(it.action!=Intent.ACTION_OPEN_DOCUMENT) throw ActivityNotFoundException()
        })
        assertEquals(listOf(MediaStore.ACTION_PICK_IMAGES,Intent.ACTION_PICK,Intent.ACTION_OPEN_DOCUMENT),seen.map { it.action })
        assertTrue(seen.last().hasCategory(Intent.CATEGORY_OPENABLE))
        assertTrue(seen.all { it.type=="image/*" && it.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION!=0 })
    }
    @Test fun nativePickerFailureStopsAsSoonAsGalleryLaunches() {
        val seen=mutableListOf<String?>()
        assertTrue(PhotoPicker.launch(33) { seen.add(it.action); if(seen.size==1) throw ActivityNotFoundException() })
        assertEquals(listOf(MediaStore.ACTION_PICK_IMAGES,Intent.ACTION_PICK),seen)
    }
    @Test fun unavailableHandlersReturnFalseAndOemSecurityFailureFallsBack() {
        val seen=mutableListOf<String?>()
        assertFalse(PhotoPicker.launch(34) { seen.add(it.action); throw ActivityNotFoundException() })
        assertEquals(3,seen.size)
        seen.clear()
        assertTrue(PhotoPicker.launch(34) { seen.add(it.action); if(seen.size==1) throw SecurityException() })
        assertEquals(listOf(MediaStore.ACTION_PICK_IMAGES,Intent.ACTION_PICK),seen)
    }
    @Test fun oldPlatformMissingGalleryFallsBackToDocuments() {
        val seen=mutableListOf<Intent>()
        assertTrue(PhotoPicker.launch(29) { seen.add(it); if(it.action==Intent.ACTION_PICK) throw ActivityNotFoundException() })
        assertEquals(listOf(Intent.ACTION_PICK,Intent.ACTION_OPEN_DOCUMENT),seen.map { it.action })
    }
}
