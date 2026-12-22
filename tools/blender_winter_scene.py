"""
Winter Dream TV Launcher — Blender asset generator
Run with: blender -b --python tools/blender_winter_scene.py
Outputs:
  app/src/main/res/drawable-nodpi/winter_dream_scene.png
  app/src/main/res/drawable-nodpi/sidebar_<name>.png
  app/src/main/res/drawable-nodpi/category_<name>.png
  renders/winter_dream_full_preview.png

The Android app keeps DPAD navigation and click targets native. Blender supplies
the rendered 3D winter environment and transparent 3D icon assets.
"""
import bpy, math, os
from mathutils import Vector

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
OUT = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
PREVIEW = os.path.join(ROOT, "renders")
os.makedirs(OUT, exist_ok=True)
os.makedirs(PREVIEW, exist_ok=True)

# Reset scene
bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.materials, bpy.data.curves, bpy.data.meshes, bpy.data.cameras, bpy.data.lights):
    pass

def mat(name, color, metallic=0.0, rough=0.35, alpha=1.0, emission=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color, alpha)
    m.use_nodes = True
    bs = m.node_tree.nodes.get("Principled BSDF")
    bs.inputs["Base Color"].default_value = (*color, alpha)
    bs.inputs["Metallic"].default_value = metallic
    bs.inputs["Roughness"].default_value = rough
    bs.inputs["Alpha"].default_value = alpha
    if emission:
        bs.inputs["Emission Color"].default_value = (*color, 1)
        bs.inputs["Emission Strength"].default_value = emission
    if alpha < 1:
        m.blend_method = 'BLEND'
    return m

snow = mat("Snow | blue-white", (0.72,0.86,0.96), rough=0.24)
ice = mat("Ice | translucent cyan", (0.18,0.62,0.82), metallic=0.35, rough=0.16, alpha=0.78)
deep = mat("Midnight blue", (0.012,0.035,0.085), rough=0.5)
wood = mat("Warm cedar", (0.22,0.075,0.035), rough=0.55)
roof = mat("Roof | frosted slate", (0.035,0.12,0.20), metallic=0.25)
gold = mat("Warm champagne gold", (0.95,0.62,0.20), metallic=0.78, rough=0.2, emission=0.25)
warm = mat("Window light", (1.0,0.48,0.12), emission=3.0)
green = mat("Evergreen", (0.015,0.19,0.13), rough=0.42)
red = mat("Bauble ruby", (0.55,0.025,0.045), metallic=0.55, rough=0.18)
black = mat("Icon dark glass", (0.012,0.055,0.10), metallic=0.45, rough=0.16)
white = mat("Icon porcelain", (0.82,0.94,1.0), metallic=0.25, rough=0.2)
glow = mat("Cyan glow", (0.12,0.72,1.0), metallic=0.35, rough=0.18, emission=1.2)

def cube(name, loc, scale, material, bevel=0.08):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o=bpy.context.object; o.name=name; o.dimensions=scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if material: o.data.materials.append(material)
    if bevel:
        mod=o.modifiers.new("Soft machined edges","BEVEL"); mod.width=bevel; mod.segments=4
        o.modifiers.new("Weighted corner normals","WEIGHTED_NORMAL")
    return o

def uv(name, loc, scale, material, segments=32):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=16, location=loc)
    o=bpy.context.object; o.name=name; o.scale=scale
    if material:o.data.materials.append(material)
    bpy.ops.object.shade_smooth()
    return o

def cone(name, loc, radius, depth, material, vertices=48):
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=radius, radius2=0, depth=depth, location=loc)
    o=bpy.context.object;o.name=name;o.data.materials.append(material)
    mod=o.modifiers.new("Soft silhouette","BEVEL");mod.width=.035;mod.segments=3
    o.modifiers.new("Normals","WEIGHTED_NORMAL")
    return o

def curve_line(name, points, bevel, material):
    c=bpy.data.curves.new(name,"CURVE");c.dimensions='3D';c.bevel_depth=bevel;c.bevel_resolution=4
    s=c.splines.new('POLY');s.points.add(len(points)-1)
    for p,co in zip(s.points,points):p.co=(*co,1)
    o=bpy.data.objects.new(name,c);bpy.context.collection.objects.link(o);o.data.materials.append(material)
    return o

# World and cinematic winter landscape
world=bpy.data.worlds.new("Winter twilight");bpy.context.scene.world=world
world.use_nodes=True;world.node_tree.nodes["Background"].inputs[0].default_value=(0.008,0.025,0.07,1)
world.node_tree.nodes["Background"].inputs[1].default_value=0.42
cube("Snow field",(0,0,-0.42),(22,13,.7),snow,0.22)
cube("Frozen reflective foreground",(0,-4.5,-.02),(22,4,.12),ice,.12)

# Distant fir forest
for x in [-9,-7.3,-5.7,4.7,6.2,8.0,9.3]:
    h=2.2+(abs(x)%3)*.45
    cone("Distant fir",(x,2.4,h*.40),.78,h,green,24)

# Wooden alpine cottage on the left
cube("Cottage body",(-5.4,1.0,1.25),(4.0,2.5,2.5),wood,.10)
# gabled roof made from two sloping roof panels
r1=cube("Roof left slope",(-6.43,1.0,2.75),(2.35,3.0,.22),roof,.06);r1.rotation_euler[1]=-.58
r2=cube("Roof right slope",(-4.37,1.0,2.75),(2.35,3.0,.22),roof,.06);r2.rotation_euler[1]=.58
cube("Snow on roof",(-5.4,1.0,2.91),(2.7,3.05,.10),snow,.10)
for x in [-6.25,-4.65]:
    cube("Golden window",(x,-.285,1.45),(.62,.05,.82),warm,.035)
    cube("Window mullion",(x,-.32,1.45),(.045,.035,.82),gold,.01)
    cube("Window crossbar",(x,-.32,1.45),(.62,.035,.045),gold,.01)
cube("Front door",(-5.4,-.31,.72),(.62,.08,1.35),deep,.04)
uv("Door knob",(-5.12,-.39,.72),(.045,.035,.045),gold)

# Center Christmas tree with layered boughs and ornaments
cube("Tree trunk",(-.2,.7,.62),(.32,.34,1.2),wood,.05)
for z,rad,dep in [(1.15,1.55,2.0),(2.05,1.22,1.8),(2.85,.88,1.55),(3.55,.55,1.2)]:
    cone("Layered Christmas tree",(-.2,.7,z),rad,dep,green,64)
for z,rad in [(1.3,1.35),(2.15,1.02),(2.95,.72),(3.62,.42)]:
    for a in [0.2,1.25,2.25,3.35,4.35,5.35]:
        x=-.2+math.cos(a)*rad*.82;y=.7+math.sin(a)*rad*.55
        uv("Ruby glass ornament",(x,y,z),(.105,.105,.105),red,24)
uv("Tree star",(-.2,.7,4.35),(.22,.22,.22),gold)
# Garland spiral
pts=[]
for i in range(160):
    t=i/159
    z=.55+t*3.55;rad=1.48*(1-t)+.12
    a=t*math.pi*10
    pts.append((-.2+math.cos(a)*rad,.7+math.sin(a)*rad*.58,z))
curve_line("Spiral golden garland",pts,.025,gold)

# Moon, sleigh and subtle star field
uv("Moon",(7.1,2.4,5.8),(.95,.95,.16),gold)
for x,z in [(5.4,5.3),(8.4,4.8),(6.1,6.7),(9.1,6.3),(3.8,5.8)]:
    uv("Distant star",(x,2.2,z),(.045,.045,.045),warm,16)
# Stylized sleigh silhouette gliding across upper-right
curve_line("Santa sleigh runner",[(4.3,1.6,5.5),(5.0,1.6,5.35),(5.8,1.6,5.38),(6.2,1.6,5.58),(5.9,1.6,5.75)],.055,gold)
cube("Sleigh body",(5.2,1.55,5.75),(1.2,.34,.28),red,.12)
uv("Sleigh seat",(5.0,1.55,5.98),(.32,.23,.22),gold)

# Snowman on the right
uv("Snowman lower",(7.0,-.1,.78),(.68,.62,.72),snow)
uv("Snowman middle",(7.0,-.1,1.72),(.49,.46,.53),snow)
uv("Snowman head",(7.0,-.1,2.42),(.36,.34,.37),snow)
for x in [6.87,7.13]: uv("Coal eye",(x,-.42,2.49),(.045,.035,.045),deep,16)
cone("Carrot nose",(7.0,-.52,2.36),.12,.42,red,24).rotation_euler[0]=math.radians(90)
cube("Snowman scarf",(7.0,-.12,1.98),(.88,.16,.15),red,.06)
cube("Snowman hat brim",(7.0,-.1,2.78),(.82,.55,.12),deep,.06)
cube("Snowman hat crown",(7.0,-.1,3.05),(.48,.43,.48),deep,.08)
uv("Hat pompom",(7.0,-.1,3.31),(.13,.13,.13),snow)

# A few softly glowing lanterns along the snow
for x in [-8,-2.8,3.0,8.6]:
    cube("Lantern post",(x,-1.7,.58),(.10,.10,1.1),deep,.025)
    uv("Lantern glow",(x,-1.7,1.2),(.16,.16,.20),warm,24)

# Camera and lighting
bpy.ops.object.camera_add(location=(0,-18,8.2))
cam=bpy.context.object;cam.name="Winter Dream Camera"
direction=Vector((0,0,2.35))-cam.location;cam.rotation_euler=direction.to_track_quat('-Z','Y').to_euler()
cam.data.type='ORTHO';cam.data.ortho_scale=20.0;bpy.context.scene.camera=cam
def area(name,loc,power,color,size,target):
    bpy.ops.object.light_add(type='AREA',location=loc);l=bpy.context.object;l.name=name;l.data.energy=power;l.data.color=color;l.data.shape='DISK';l.data.size=size
    l.rotation_euler=(Vector(target)-l.location).to_track_quat('-Z','Y').to_euler()
area("Moonlight",(1,-8,9),1800,(.42,.68,1),8,(0,0,1))
area("Cottage warm bounce",(-5,-3,4),500,(1,.48,.2),4,(-5,0,1))
area("Tree rim",(0,3,7),1100,(.22,.58,1),5,(0,0,2))
scene=bpy.context.scene
available_engines = {item.identifier for item in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items}
scene.render.engine = 'BLENDER_EEVEE_NEXT' if 'BLENDER_EEVEE_NEXT' in available_engines else 'BLENDER_EEVEE'
scene.eevee.taa_render_samples=48
scene.render.resolution_x=1920;scene.render.resolution_y=1080;scene.render.resolution_percentage=100
scene.render.image_settings.file_format='PNG';scene.render.film_transparent=False
scene.view_settings.view_transform='AgX'
scene.camera.data.lens=50

# Save project before rendering.
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(PREVIEW,"winter_dream_scene.blend"))
scene.render.filepath=os.path.join(OUT,"winter_dream_scene.png")
bpy.ops.render.render(write_still=True)

# Transparent 3D icons: extruded enamel glyphs on beveled glass medallions.
def icon_base(name):
    bpy.ops.object.select_all(action='DESELECT')
    bpy.ops.mesh.primitive_cylinder_add(vertices=96, radius=1.0, depth=.22, location=(0,0,0))
    base=bpy.context.object;base.name=name+" | glass medallion";base.data.materials.append(black)
    bevel=base.modifiers.new("Polished rounded rim","BEVEL");bevel.width=.10;bevel.segments=6
    base.modifiers.new("Weighted normals","WEIGHTED_NORMAL")
    bpy.ops.mesh.primitive_torus_add(major_radius=.91,minor_radius=.035,major_segments=64,minor_segments=12,location=(0,0,.13))
    bpy.context.object.data.materials.append(glow)
    return base

def icon_shape(kind):
    # All icon parts are real extruded meshes/curves, not flat Unicode glyphs.
    if kind=="home":
        curve_line("Home roof", [(-.55,-.02,.36),(0,.55,.36),(.55,-.02,.36)], .095, white)
        cube("Home body",(0,-.25,.36),(.82,.55,.16),white,.045)
        cube("Home door",(0,-.35,.47),(.20,.35,.08),glow,.025)
    elif kind=="tv":
        cube("TV enamel screen",(0,0,.34),(1.05,.72,.16),white,.10)
        cube("TV inner display",(0,0,.435),(.78,.48,.035),glow,.045)
        curve_line("TV antenna",[(-.18,.38,.35),(0,.58,.35),(.18,.38,.35)],.035,gold)
    elif kind=="movies":
        cube("Film frame",(0,0,.34),(.95,.78,.15),white,.08)
        for x in [-.36,.36]:
            for y in [-.27,-.09,.09,.27]:
                cube("Film perforation",(x,y,.43),(.09,.08,.025),deep,.015)
        # play triangle
        verts=[(-.10,-.22,.48),(-.10,.22,.48),(.27,0,.48)]
        mesh=bpy.data.meshes.new("Play triangle mesh");mesh.from_pydata(verts,[],[(0,1,2)])
        ob=bpy.data.objects.new("Raised play symbol",mesh);bpy.context.collection.objects.link(ob);ob.data.materials.append(glow)
        sol=ob.modifiers.new("Raised enamel","SOLIDIFY");sol.thickness=.06
    elif kind=="games":
        uv("Controller left grip",(-.34,-.08,.35),(.38,.28,.14),white)
        uv("Controller right grip",(.34,-.08,.35),(.38,.28,.14),white)
        cube("Controller bridge",(0,.05,.35),(.65,.42,.16),white,.13)
        cube("D-pad horizontal",(-.28,.03,.47),(.32,.09,.06),deep,.025)
        cube("D-pad vertical",(-.28,.03,.47),(.09,.32,.06),deep,.025)
        for x,y in [(.25,.13),(.43,-.02),(.25,-.17)]:
            uv("Controller button",(x,y,.48),(.075,.075,.05),gold,20)
    elif kind=="music":
        cube("Music stem",(0,.05,.36),(.13,.78,.14),white,.035)
        cube("Music top bar",(.25,.40,.36),(.62,.13,.14),white,.035)
        uv("Music note left",(-.17,-.35,.38),(.23,.16,.12),glow)
        uv("Music note right",(.42,-.22,.38),(.23,.16,.12),glow)
    elif kind=="apps":
        for x in [-.28,0,.28]:
            for y in [-.28,0,.28]:
                cube("App tile",(x,y,.36),(.20,.20,.16),white,.045)
    elif kind=="settings":
        uv("Settings hub",(0,0,.38),(.28,.28,.16),white)
        bpy.ops.mesh.primitive_torus_add(major_radius=.52,minor_radius=.12,major_segments=48,minor_segments=12,location=(0,0,.37))
        bpy.context.object.data.materials.append(white)
        for a in range(0,360,45):
            t=math.radians(a)
            cube("Gear tooth",(.57*math.cos(t),.57*math.sin(t),.37),(.22,.22,.16),white,.045).rotation_euler[2]=t
        uv("Gear center",(0,0,.53),(.12,.12,.08),glow)

def render_icon(kind, filename):
    # Remove landscape, then build icon in a clean collection.
    bpy.ops.object.select_all(action='SELECT');bpy.ops.object.delete(use_global=False)
    icon_base(kind);icon_shape(kind)
    bpy.ops.object.camera_add(location=(0,-4.4,2.6))
    c=bpy.context.object;c.data.type='ORTHO';c.data.ortho_scale=3.65
    c.rotation_euler=(Vector((0,0,.2))-c.location).to_track_quat('-Z','Y').to_euler();scene.camera=c
    bpy.ops.object.light_add(type='AREA',location=(-2,-3,4));bpy.context.object.data.energy=520;bpy.context.object.data.shape='DISK';bpy.context.object.data.size=4
    bpy.ops.object.light_add(type='AREA',location=(2,1,2));bpy.context.object.data.energy=300;bpy.context.object.data.color=(.2,.65,1)
    scene.render.resolution_x=512;scene.render.resolution_y=512;scene.render.resolution_percentage=100
    scene.render.film_transparent=True;scene.render.image_settings.color_mode='RGBA'
    scene.render.filepath=os.path.join(OUT,filename)
    bpy.ops.render.render(write_still=True)

for k in ["home","tv","movies","games","music","apps","settings"]:
    render_icon(k,"sidebar_"+k+".png")
# Main categories reuse the same 3D designs at a larger native size.
for k in ["tv","movies","games","music","apps"]:
    render_icon(k,"category_"+k+".png")

# Restore landscape scene in the saved .blend remains available; script is repeatable.
print("Winter Dream Blender assets rendered to", OUT)
