package vn.cubeflow

import android.content.Context
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.GestureDetector
import android.view.MotionEvent
import java.nio.*
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Frame(val state: CubeState, val move: Move? = null, val hint: Move? = null,
    val wrong: Boolean = false, val sequence: Long = 0)

class CubeGLSurfaceView(context: Context) : GLSurfaceView(context) {
    private val scene = Scene()
    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(scene)
    }
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            queueEvent { scene.vx=0f; scene.vy=0f }
            return true
        }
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
                    queueEvent { scene.vx=0f; scene.vy=0f }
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
        return multi || gestures.onTouchEvent(event)
    }
    private fun pair(e: MotionEvent): FingerPair {
        val i=if(e.getPointerId(0)<e.getPointerId(1)) 0 else 1
        return FingerPair(e.getX(i),e.getY(i),e.getX(1-i),e.getY(1-i))
    }
    fun home() = queueEvent { scene.camera=Quaternion.defaultOrbit; scene.vx=0f; scene.vy=0f }
    fun gyro(q: Quaternion) { scene.live=q }
    fun present(frame: Frame, prefs: Settings, dark: Boolean) = queueEvent { scene.present(frame,prefs,dark) }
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
private val quad = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to -1, 1 to 1, -1 to 1)
private class Mesh {
    val buf: FloatBuffer = ByteBuffer.allocateDirect(1800*STRIDE*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun point(p: V, n: V, x: Float, y: Float, depth: Float, tint: Int, mode: Float, rotating: Boolean) {
        val t = Tile(p,n)
        val a=t.right
        val b=t.up
        buf.put(p.x+a.x*x+b.x*y+n.x*depth).put(p.y+a.y*x+b.y*y+n.y*depth).put(p.z+a.z*x+b.z*y+n.z*depth)
        buf.put(n.x.toFloat()).put(n.y.toFloat()).put(n.z.toFloat())
        buf.put(x).put(y)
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

private object MoveArrowOverlay {
    fun add(mesh: Mesh, m: Move, wrong: Boolean) {
        val color = if (wrong) 0xFF3B30 else 0x34C759
        val dir = if (m.q==3) 1 else -1
        for (outline in listOf(true,false)) repeat(if (m.q==2) 2 else 1) { part ->
            val width=if(outline) .14f else .086f
            fun point(angle: Float, r: Float) {
                val rad = (angle*dir + part*180)*PI/180
                mesh.point(V(0,0,0),m.axis,r*cos(rad).toFloat(),r*sin(rad).toFloat(),1.535f,if(outline) 0x142336 else color,3f,false)
            }
            for (a in (if(outline) -114 else -110) until 10 step 4) for ((u,v) in quad) {
                point(a+2f+u*2,.86f+width*v)
            }
            if(outline) { point(6f,.45f); point(6f,1.25f); point(49f,.86f) }
            else { point(9f,.55f); point(9f,1.18f); point(42f,.86f) }
        }
    }
}

private class Scene : GLSurfaceView.Renderer {
    var camera=Quaternion.defaultOrbit
    var vx=0f
    var vy=0f
    @Volatile var live=Quaternion()
    private var smooth=Quaternion()
    private var frame=Frame(CubeState())
    private var prefs=Settings()
    private var dark=false
    private var start=0L
    private var last=0L
    private var turn: Move?=null
    private var dirty=true
    private var program=0
    private val body=Mesh()
    private val arrow=Mesh()
    private val projection=FloatArray(16)
    private val mvp=FloatArray(16)
    private val model=FloatArray(16)
    private var locs=IntArray(0)
    fun orbit(x: Float,y: Float) {
        camera=Quaternion.angle(X,y)*Quaternion.angle(Y,x)*camera
    }
    fun present(next: Frame, settings: Settings, night: Boolean) {
        if (next.sequence != frame.sequence || next.state != frame.state) {
            turn=next.move?.takeIf { frame.state.turn(it) == next.state }
            start=System.nanoTime()
        }
        dirty = dirty || next != frame || settings != prefs
        frame=next; prefs=settings; dark=night
    }
    private fun mesh() {
        body.buf.clear()
        arrow.buf.clear()
        val faces=frame.state.faces
        val colors=prefs.palette.map { it.toInt(16) }
        for (i in -1..1) for (j in -1..1) for (k in -1..1) {
            val p=V(i,j,k)
            for (n in normals) {
                val idx=tiles.indexOf(Tile(p,n))
                val f=if (idx>=0) FACES.indexOf(faces[idx]) else -1
                val mode=when {
                    f<0 -> 0f
                    prefs.badge && prefs.scheme!=0 && f==0 && idx%9==4 -> 2f
                    else -> 1f
                }
                for ((x,y) in quad) body.point(p,n,x*.497f,y*.497f,.497f,colors.getOrNull(f) ?: 0,mode,turn?.affects(p)==true)
            }
        }
        if (turn==null) frame.hint?.let { MoveArrowOverlay.add(arrow,it,frame.wrong) }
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
        locs=listOf("vp","model","layer","gloss").map { glGetUniformLocation(program,it) }.toIntArray()
        glEnable(GL_DEPTH_TEST)
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int,height: Int) {
        glViewport(0,0,width,height)
        val a=width.toFloat()/height.coerceAtLeast(1)
        val r=2.82f*max(1f,1/a)
        Matrix.orthoM(projection,0,-r*a,r*a,-r,r,-8f,8f)
    }
    override fun onDrawFrame(gl: GL10?) {
        val now=System.nanoTime()
        val dt=((now-last)*1e-9f).coerceIn(0f,.06f)
        last=now
        if (abs(vx)+abs(vy)>.05f) {
            orbit(vx*dt,vy*dt)
            vx*=exp(-7f*dt); vy*=exp(-7f*dt)
        }
        smooth=smooth.slerp(live,1-exp(-32f*dt))
        val rotation=camera*prefs.offset*smooth
        rotation.matrix().copyInto(model)
        Matrix.multiplyMM(mvp,0,projection,0,model,0)
        val t=((now-start)/120000000f).coerceIn(0f,1f)
        if (turn!=null && t>=1f) { turn=null; dirty=true }
        if (dirty) mesh()
        val layer=turn?.let { m ->
            // Vertices already carry destination stickers. Start with the inverse transform.
            Quaternion.angle(m.axis,(if (m.q==3) -90f else 90f*m.q)*(1-t).pow(3))
        } ?: Quaternion()
        if (dark) glClearColor(.06667f,.06667f,.07451f,1f) else glClearColor(.93725f,.93725f,.95686f,1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glUniformMatrix4fv(locs[0],1,false,mvp,0)
        glUniformMatrix4fv(locs[1],1,false,model,0)
        glUniformMatrix4fv(locs[2],1,false,layer.matrix(),0)
        glUniform1f(locs[3],if (prefs.gloss && prefs.scheme!=0) 1f else 0f)
        body.draw()
        if (arrow.buf.position()>0) {
            glDisable(GL_DEPTH_TEST)
            arrow.draw()
            glEnable(GL_DEPTH_TEST)
        }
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
out vec3 n, color;
out vec2 uv;
flat out float kind;
void main(){
    mat4 m = moving > 0.5 ? layer : mat4(1.0);
    gl_Position=vp*m*vec4(pos,1.0);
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
out vec4 pixel;
void main(){
    if(kind>2.5){pixel=vec4(color,1.0);return;}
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
    vec3 face=tile*light+vec3(.07+gloss*.15)*rim;
    face+=gloss*(.045+.09*smoothstep(.33,.47,uv.y+.17*uv.x));
    pixel=vec4(mix(plastic,face,mask),1.);
}
"""
