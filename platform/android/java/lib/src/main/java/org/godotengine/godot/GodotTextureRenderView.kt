/**************************************************************************/
/*  GodotTextureRenderView.kt                                             */
/**************************************************************************/
/*                         This file is part of:                          */
/*                             GODOT ENGINE                               */
/*                        https://godotengine.org                         */
/**************************************************************************/

package org.godotengine.godot

import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import org.godotengine.godot.input.GodotInputHandler
import org.godotengine.godot.vulkan.VkRenderer
import org.godotengine.godot.vulkan.VkThread

/**
 * A render view backed by a [TextureView].
 *
 * Unlike a [android.view.SurfaceView], whose surface is its own layer in the window compositor,
 * a [TextureView] is drawn by the view hierarchy: what the app's views draw before it is behind it
 * and what they draw after it is over it. That is what lets the shell place the engine's view inside
 * its own hierarchy (e.g. under a bottom sheet) instead of only above or behind everything.
 */
class GodotTextureRenderView(
		private val godot: Godot,
		private val inputHandler: GodotInputHandler,
		shouldBeTranslucent: Boolean,
) : TextureView(godot.context), GodotRenderView, TextureView.SurfaceTextureListener {
	private val renderer = VkRenderer()
	private var surface: Surface? = null
	private var vkThread: VkThread? = null

	init {
		isFocusableInTouchMode = true
		isClickable = false
		if (shouldBeTranslucent) {
			isOpaque = false
		}
		surfaceTextureListener = this
	}

	override fun getView() = this

	override fun startRenderer() {
		val thread = VkThread({ surface }, renderer)
		vkThread = thread
		thread.start()
	}

	override fun queueOnRenderThread(event: Runnable) {
		vkThread?.queueEvent(event)
	}

	override fun onActivityPaused() {
		vkThread?.queueEvent {
			GodotLib.focusout()
			renderer.onVkPause()
		}
	}

	override fun onActivityStopped() {
		vkThread?.onPause()
	}

	override fun onActivityResumed() {
		vkThread?.queueEvent {
			renderer.onVkResume()
			GodotLib.focusin()
		}
	}

	override fun onActivityStarted() {
		vkThread?.onResume()
	}

	override fun blockingExitRenderer(blockingTimeInMs: Long): Boolean =
			vkThread?.requestExitAndWait(blockingTimeInMs) ?: true

	override fun getInputHandler(): GodotInputHandler = inputHandler

	override fun onTouchEvent(event: MotionEvent): Boolean {
		super.onTouchEvent(event)
		return inputHandler.onTouchEvent(event)
	}

	override fun configurePointerIcon(pointerType: Int, imagePath: String?, hotSpotX: Float, hotSpotY: Float) {}

	override fun setPointerIcon(pointerType: Int) {}

	override fun canCapturePointer(): Boolean = false

	// TextureView.SurfaceTextureListener

	override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
		surface = Surface(texture)
		vkThread?.onSurfaceChanged(width, height)
	}

	override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
		vkThread?.onSurfaceChanged(width, height)
	}

	override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
		vkThread?.onSurfaceDestroyed()
		surface?.release()
		surface = null
		return true
	}

	override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}
}
