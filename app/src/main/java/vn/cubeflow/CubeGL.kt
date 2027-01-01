package vn.cubeflow

import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.GestureDetector
import android.view.MotionEvent
import java.nio.*
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Frame(val state: CubeState, val move: Move? = null, val hint: Move? = null,
    val wrong: Boolean = false, val sequence: Long = 0, val focus: Set<String> = emptySet(),
    val label: Move? = hint)

private object CubeConfig : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10,display: EGLDisplay): EGLConfig {
        fun choose(samples: Int): EGLConfig? {
            val spec=intArrayOf(EGL10.EGL_SURFACE_TYPE,EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_RENDERABLE_TYPE,0x40, // EGL_OPENGL_ES3_BIT_KHR
                EGL10.EGL_RED_SIZE,8,EGL10.EGL_GREEN_SIZE,8,EGL10.EGL_BLUE_SIZE,8,
                EGL10.EGL_ALPHA_SIZE,8,EGL10.EGL_DEPTH_SIZE,16,EGL10.EGL_STENCIL_SIZE,8,
                EGL10.EGL_SAMPLE_BUFFERS,if(samples>0) 1 else 0,EGL10.EGL_SAMPLES,samples,EGL10.EGL_NONE)
            val count=IntArray(1)
            val configs=arrayOfNulls<EGLConfig>(1)
            return if(egl.eglChooseConfig(display,spec,configs,1,count) && count[0]>0) configs[0] else null
        }
        return choose(4) ?: requireNotNull(choose(0)) { "No compatible OpenGL ES 3 window" }
    }
}

class CubeGLSurfaceView(context: Context) : GLSurfaceView(context) {
    var onRear: (Boolean)->Unit={}
    private val scene = Scene { rear -> post { onRear(rear) } }
    fun peek()=queueEvent { scene.peek() }
    init {
        setEGLContextClientVersion(3)
        // The stencil prevents the back half of a ring painting over its own front half.
        setEGLConfigChooser(CubeConfig)
        preserveEGLContextOnPause = true
        setRenderer(scene)
    }
    private var tapped=false
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent)=true
        override fun onSingleTapUp(e: MotionEvent): Boolean { tapped=true; return true }
        override fun onDoubleTap(e: MotionEvent): Boolean { home(); return true }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            val scale = 175f/width.coerceAtLeast(1)
            queueEvent { scene.orbit(-dx*scale,-dy*scale) }
            return true
        }
        override fun onFling(e1: MotionEvent?,e2: MotionEvent,velocityX: Float,velocityY: Float): Boolean {
            val scale = 110f/width.coerceAtLeast(1)
            queueEvent {
                scene.vx = (velocityX*scale).coerceIn(-450f,450f)
                scene.vy = (velocityY*scale).coerceIn(-450f,450f)
            }
            return true
        }
    })
    private var multi=false
    private var previous: FingerPair?=null
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                queueEvent { scene.cancelCamera() }
                multi=false
                previous=null
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if(!multi) {
                    val cancel=MotionEvent.obtain(event)
                    cancel.action=MotionEvent.ACTION_CANCEL
                    gestures.onTouchEvent(cancel)
                    cancel.recycle()
                    queueEvent { scene.cancelCamera() }
                }
                multi=true
                previous=pair(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                previous=null
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                previous=null
            }
            MotionEvent.ACTION_MOVE -> if(multi && event.pointerCount==2) {
                val current=pair(event)
                previous?.let {
                    val rotation=it.rotationTo(current,width,height)
                    queueEvent { scene.camera=rotation*scene.camera }
                }
                previous=current
            }
        }
        if(multi) return true
        tapped=false
        val handled=gestures.onTouchEvent(event)
        return if(tapped && event.actionMasked==MotionEvent.ACTION_UP) performClick() else handled
    }
    private fun pair(e: MotionEvent): FingerPair {
        val i=if(e.getPointerId(0)<e.getPointerId(1)) 0 else 1
        return FingerPair(e.getX(i),e.getY(i),e.getX(1-i),e.getY(1-i))
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    fun home() = queueEvent { scene.glide(Quaternion.defaultOrbit) }
    fun gyro(q: Quaternion,offset: Quaternion) { scene.live=Pose(q,offset) }
    fun replayPose(q: Quaternion) { scene.replay=q }
    fun confirmRotation()=queueEvent { scene.confirmed=System.nanoTime() }
    fun enqueue(frame: Frame,replaying: Boolean=false)=queueEvent { scene.present(frame,replaying) }
    fun style(prefs: Settings,dark: Boolean)=queueEvent { scene.style(prefs,dark) }
}


// Two parallel fingers orbit around the camera axes. Twisting the fingertips rolls the view.
internal data class FingerPair(val x: Float,val y: Float,val u: Float,val v: Float) {
    fun rotationTo(to: FingerPair,width: Int,height: Int): Quaternion {
        val yaw=(to.x+to.u-x-u)*90f/width.coerceAtLeast(1)
        val pitch=(to.y+to.v-y-v)*90f/height.coerceAtLeast(1)
        val dx=u-x
        val dy=v-y
        val rx=to.u-to.x
        val ry=to.v-to.y
        val roll=if(dx*dx+dy*dy<64f || rx*rx+ry*ry<64f) 0f else
            atan2(dy*rx-dx*ry,dx*rx+dy*ry)*180f/PI.toFloat()
        return Quaternion.angle(Z,roll)*Quaternion.angle(X,pitch)*Quaternion.angle(Y,yaw)
    }
}

private const val STRIDE = 13
private class Mesh {
    val buf: FloatBuffer = ByteBuffer.allocateDirect(MAX_VERTICES*STRIDE*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun point(p: V, n: V, x: Float, y: Float, depth: Float, tint: Int, mode: Float, rotating: Boolean, arc: Float=x) {
        val t = Tile(p,n)
        val a=t.right
        val b=t.up
        buf.put(p.x+a.x*x+b.x*y+n.x*depth).put(p.y+a.y*x+b.y*y+n.y*depth).put(p.z+a.z*x+b.z*y+n.z*depth)
        buf.put(n.x.toFloat()).put(n.y.toFloat()).put(n.z.toFloat())
        buf.put(arc).put(y)
        for (s in 16 downTo 0 step 8) buf.put(((tint shr s) and 255)/255f)
        buf.put(mode).put(if (rotating) 1f else 0f)
    }
    fun draw() {
        val count = buf.position()/STRIDE
        var pos=0
        intArrayOf(3,3,2,3,1,1).forEachIndexed { loc, size ->
            buf.position(pos)
            glEnableVertexAttribArray(loc)
            glVertexAttribPointer(loc,size,GL_FLOAT,false,STRIDE*4,buf)
            pos += size
        }
        glDrawArrays(GL_TRIANGLES,0,count)
        buf.position(count*STRIDE)
    }
}

private data class Pose(val q: Quaternion=Quaternion(),val offset: Quaternion=Quaternion())
private class Scene(val rearChanged:(Boolean)->Unit) : GLSurfaceView.Renderer {
    var camera=Quaternion.defaultOrbit
    var vx=0f
    var vy=0f
    @Volatile var live=Pose()
    @Volatile var replay=Quaternion()
    var confirmed=0L
    private var replaying=false
    private var resetPose=true
    private var offset=Quaternion()
    private var smooth=Quaternion()
    private var frame=Frame(CubeState())
    private var prefs=Settings()
    private var dark=false
    private var last=0L
    private val turns=TurnQueue()
    private val turn get()=turns.move
    private var dirty=true
    private var program=0
    private val sprite=BadgeSprite()
    private var wasRear=false
    private var glideStart=0L
    private var from=Quaternion()
    private var goal: Quaternion?=null
    fun cancelCamera() {
        vx=0f; vy=0f
        goal=null
    }
    fun glide(to: Quaternion) {
        cancelCamera()
        from=camera
        goal=to
        glideStart=System.nanoTime()
    }
    fun peek() {
        val m=frame.hint ?: return
        glide(m.peekRotation()*smooth.roomPose(offset,replaying).inverse())
    }
    private val body=Mesh()
    private val arrow=Mesh()
    private val projection=FloatArray(16)
    private val mvp=FloatArray(16)
    private val model=FloatArray(16)
    private var locs=IntArray(0)
    fun orbit(x: Float,y: Float) {
        camera=Quaternion.angle(X,y)*Quaternion.angle(Y,x)*camera
    }
    fun present(next: Frame,playback: Boolean) {
        val switched=playback!=replaying
        turns.offer(next,switched)
        resetPose=resetPose || switched
        dirty=dirty || switched || next!=frame
        frame=next
        replaying=playback
    }
    fun style(settings: Settings,night: Boolean) {
        dirty=dirty || settings!=prefs || night!=dark
        prefs=settings
        dark=night
    }
    private fun mesh() {
        body.buf.clear()
        arrow.buf.clear()
        val faces=turns.state.faces
        val colors=prefs.palette.map { it.toInt(16) }
        for (i in -1..1) for (j in -1..1) for (k in -1..1) {
            val p=V(i,j,k)
            val muted=prefs.masking && frame.focus.isNotEmpty() &&
                tiles.indices.filter { tiles[it].position==p }.map { faces[it] }.sorted().let {
                    it.size>1 && it.joinToString("") !in frame.focus
                }
            for (n in normals) {
                val idx=tiles.indexOf(Tile(p,n))
                val f=if (idx>=0) FACES.indexOf(faces[idx]) else -1
                val mode=when {
                    f<0 -> 0f
                    prefs.badge && prefs.scheme!=0 && f==0 && idx%9==4 -> 2f
                    else -> 1f
                }
                for ((x,y) in quad) body.point(p,n,x*.497f,y*.497f,.497f,if(muted && f>=0) 0x656B77 else colors.getOrNull(f) ?: 0,if(muted && f>=0) 1f else mode,turn?.affects(p)==true)
            }
        }
        if (turn==null) frame.hint?.let { m ->
            val tint=if(frame.wrong) prefs.undoColor else prefs.hintColor
            MoveArrowOverlay.build(m) { x,y,z,arc,outline ->
                arrow.point(V(0,0,0),m.axis,x,y,z,if(outline) 0x101827 else tint,
                    if(outline) 4f else 3f,false,arc)
            }
        }
        dirty=false
    }
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program=glCreateProgram()
        for ((type,code) in listOf(GL_VERTEX_SHADER to vertex, GL_FRAGMENT_SHADER to fragment)) {
            val s=glCreateShader(type)
            glShaderSource(s,code); glCompileShader(s)
            val ok=IntArray(1)
            glGetShaderiv(s,GL_COMPILE_STATUS,ok,0)
            check(ok[0]==1) { glGetShaderInfoLog(s) }
            glAttachShader(program,s); glDeleteShader(s)
        }
        glLinkProgram(program)
        val status=IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS,status,0)
        check(status[0]==1) { glGetProgramInfoLog(program) }
        glUseProgram(program)
        locs=listOf("vp","model","layer","gloss","passType","rearTint","badgeRect","badgeImage").map { glGetUniformLocation(program,it) }.toIntArray()
        sprite.create()
        glEnable(GL_DEPTH_TEST)
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int,height: Int) {
        glViewport(0,0,width,height)
        val a=width.coerceAtLeast(1).toFloat()/height.coerceAtLeast(1)
        val r=FRUSTUM*max(1f,1/a.coerceAtLeast(.01f))
        Matrix.orthoM(projection,0,-r*a,r*a,-r,r,-8f,8f)
    }
    override fun onDrawFrame(gl: GL10?) {
        val now=System.nanoTime()
        val dt=((now-last)*1e-9f).coerceIn(0f,.06f)
        last=now
        goal?.let {
            val t=((now-glideStart)/200_000_000f).coerceIn(0f,1f)
            camera=from.slerp(it,t*t*(3f-2f*t))
            if(t>=1f) goal=null
        }
        if (abs(vx)+abs(vy)>.05f) {
            orbit(vx*dt,vy*dt)
            vx*=exp(-7f*dt); vy*=exp(-7f*dt)
        }
        val pose=live
        val target=if(replaying) replay else pose.q
        smooth=if(resetPose || offset!=pose.offset && !replaying) target else smooth.slerp(target,1-exp(-32f*dt))
        offset=pose.offset
        resetPose=false
        val rotation=camera*smooth.roomPose(offset,replaying)
        rotation.matrix().copyInto(model)
        Matrix.multiplyMM(mvp,0,projection,0,model,0)
        val pulse=(now-confirmed)/240_000_000f
        if(pulse in 0f..1f) {
            val scale=1f+.045f*sin(PI.toFloat()*pulse)
            Matrix.scaleM(mvp,0,scale,scale,scale)
        }
        if(turns.advance(now,prefs.turnMs)) dirty=true
        val t=turns.progress
        if (dirty) mesh()
        val layer=turn?.let { m ->
            // Vertices already carry destination stickers. Start with the inverse transform.
            Quaternion.angle(m.axis,(if (m.q==3) -90f else 90f*m.q)*(1-t).pow(3))
        } ?: Quaternion()
        if (dark) glClearColor(.06667f,.06667f,.07451f,1f) else glClearColor(.93725f,.93725f,.95686f,1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT or GL_STENCIL_BUFFER_BIT)
        glUniformMatrix4fv(locs[0],1,false,mvp,0)
        glUniformMatrix4fv(locs[1],1,false,model,0)
        glUniformMatrix4fv(locs[2],1,false,layer.matrix(),0)
        glUniform1f(locs[3],if (prefs.gloss && prefs.scheme!=0) 1f else 0f)
        glUniform1i(locs[4],0)
        glDepthFunc(GL_LEQUAL)
        glDepthMask(true)
        body.draw()
        val hint=frame.hint
        val rear=hint!=null && hint.axis.backFacing(model)
        if(wasRear!=rear) { wasRear=rear; rearChanged(rear) }
        if(hint==null || arrow.buf.position()==0) return
        glEnable(GL_STENCIL_TEST)
        glStencilFunc(GL_ALWAYS,1,0xff)
        glStencilOp(GL_KEEP,GL_KEEP,GL_REPLACE)
        arrow.draw()
        glStencilFunc(GL_EQUAL,0,0xff)
        // Fill is submitted first. Blend each hidden pixel only once.
        glStencilOp(GL_KEEP,GL_KEEP,GL_INCR)
        val secondary=if(frame.wrong) prefs.rearUndo else prefs.rearColor
        glDepthMask(false)
        glEnable(GL_BLEND)
        if(prefs.rearStyle!=2) {
            glDepthFunc(GL_GREATER)
            glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA)
            glUniform1i(locs[4],if(prefs.rearStyle==0) 1 else 2)
            glUniform3f(locs[5],(secondary shr 16 and 255)/255f,(secondary shr 8 and 255)/255f,(secondary and 255)/255f)
            arrow.draw()
        }
        glDisable(GL_STENCIL_TEST)
        if(prefs.moveBadge && !(rear && prefs.rearStyle==2 && hint.depth()>0f)) {
            val accent=if(rear) secondary else if(frame.wrong) prefs.undoColor else prefs.hintColor
            sprite.bind(frame.label ?: hint,rear,accent)
            val axis=hint.axis
            val depth=hint.depth()
            fun project(row: Int)=depth*(mvp[row]*axis.x+mvp[row+4]*axis.y+mvp[row+8]*axis.z)
            glUniform4f(locs[6],project(0),if(depth==0f) 2.82f*projection[5] else project(1),
                .58f*projection[0],.32625f*projection[5])
            glUniform1i(locs[7],0)
            glUniform1i(locs[4],3)
            glDepthFunc(GL_ALWAYS)
            glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA)
            glDrawArrays(GL_TRIANGLE_STRIP,0,4)
        }
        glDepthMask(true)
        glDepthFunc(GL_LEQUAL)
        glDisable(GL_BLEND)
    }
}
private const val vertex="""#version 300 es
layout(location=0) in vec3 pos;
layout(location=1) in vec3 normal;
layout(location=2) in vec2 localPos;
layout(location=3) in vec3 tint;
layout(location=4) in float mode;
layout(location=5) in float moving;
uniform mat4 vp, model, layer;
uniform highp int passType;
uniform highp vec4 badgeRect;
out float v_arc;
out vec3 n, color;
out vec2 uv;
flat out float kind;
void main(){
    v_arc=localPos.x;
    if(passType==3) {
        vec2 corner=vec2(float(gl_VertexID & 1),float(gl_VertexID >> 1));
        gl_Position=vec4(badgeRect.xy+(corner*2.-1.)*badgeRect.zw,0.,1.);
        uv=vec2(corner.x,1.-corner.y);
        color=vec3(1.); n=vec3(0.); kind=5.;
        return;
    }
    mat4 m = moving > 0.5 ? layer : mat4(1.0);
    gl_Position=vp*m*vec4(pos,1.0);
    // Separate coplanar outline and fill by several 16-bit depth units.
    // Bias the occlusion test toward the eye to avoid dashing a visible fill.
    if(mode>2.5) gl_Position.z-=passType==0 ? (mode<3.5 ? .0005 : 0.) : (mode<3.5 ? .0015 : .001);
    n=mat3(model)*mat3(m)*normal;
    uv=localPos; color=tint; kind=mode;
}
"""
private const val fragment="""#version 300 es
precision highp float;
in vec3 n, color;
in vec2 uv;
flat in float kind;
uniform float gloss;
uniform highp int passType;
uniform vec3 rearTint;
uniform sampler2D badgeImage;
in float v_arc;
out vec4 pixel;
void main(){
    if(passType==3){pixel=texture(badgeImage,uv);return;}
    if(kind>2.5){
        if(passType==0){pixel=vec4(color,1.);return;}
        float x=v_arc/0.38;
        float aa=clamp(fwidth(x),0.01,0.18);
        float dash=1.-smoothstep(.29-aa,.29+aa,abs(fract(x)-.5));
        if(passType==1 && dash<=0.) discard;
        pixel=vec4(kind>3.5 ? vec3(.055,.09,.15) : rearTint,
            (passType==1 ? dash : 1.)*(kind>3.5 ? .46 : .68));
        return;
    }
    vec2 d=abs(uv)-0.354;
    float edge=length(max(d,0.0))+min(max(d.x,d.y),0.0)-0.105;
    float aa=max(fwidth(edge),0.002);
    float mask=kind<0.5?0.0:1.0-smoothstep(-aa,aa,edge);
    float light=0.76+0.26*max(0.0,dot(n,normalize(vec3(-0.42,0.8,0.6))));
    vec3 tile=color;
    if(kind>1.5){
        float ring=length(uv);
        if(ring<0.28) tile=vec3(1.,0.78,0.03);
        if(abs(ring-0.18)<0.05 || length(uv-vec2(.02,.01))<.08) tile=vec3(.08,.12,.18);
        else if(ring<.16) tile=vec3(1.);
    }
    float rim=smoothstep(-.065,0.0,edge);
    vec3 plastic=mix(vec3(.058,.067,.085),color*.29,gloss*.65);
    float bevel=dot(normalize(uv+vec2(.0001)),normalize(vec2(-.5,.85)));
    float groove=smoothstep(-.006,.038,edge);
    plastic*=1.-.38*groove;
    vec3 face=tile*light+vec3(.055+.08*bevel+gloss*.13)*rim;
    face+=gloss*(.045+.09*smoothstep(.33,.47,uv.y+.17*uv.x));
    pixel=vec4(mix(plastic,face,mask),1.);
}
"""
