/**
 * port (user decision 2026-12-05): the GPU backend seam. Every call into the graphics API made by RTMR's own code
 * (buffer / vertex array objects, draws, queries, textures, programs, state queries) goes through the classes of this
 * package; outside it no class refers to {@code org.lwjgl.opengl} or to the raw {@code _gl*} functions of Mojang's
 * {@code com.mojang.blaze3d.platform.GlStateManager} ({@code tools/check-gpu-seam.sh}). The two exceptions are the
 * mixins into Mojang's GL layer and the pack script stand-in {@code compat.GL11}, which extends LWJGL's GL11 so that
 * every LWJGL2 constant and call a script names still resolves.
 * <p>
 * These classes are the OpenGL implementation; the operations are named by what they do rather than by GL function, so
 * that a later backend (Vulkan, or Mojang's own successor of its GL layer) replaces the bodies here and nothing else.
 * Calls Mojang's RenderSystem makes for RTMR (shaders, blend / depth state) are Mojang's API and move with it.
 * Render thread only, as the GL calls they stand for.
 */
package tw.com.c_trec.rtmr.render.gpu;
