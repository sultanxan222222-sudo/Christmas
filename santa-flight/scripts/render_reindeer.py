#!/usr/bin/env python3
"""Render the existing CC0 Quaternius reindeer Gallop clip into Android sprite frames."""
import bpy, math, os, urllib.request
from mathutils import Vector
from PIL import Image

ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__),"..","src/main/res/drawable-nodpi"))
os.makedirs(ROOT,exist_ok=True)
URL="https://static.poly.pizza/a9c69fbc-bf7c-4585-9a49-a82e0be1ac6b.glb"
MODEL=os.path.join("/tmp","quaternius_reindeer.glb")
if not os.path.exists(MODEL):
    req=urllib.request.Request(URL,headers={"User-Agent":"SantaFlight-CC0-asset-builder/1.0"})
    with urllib.request.urlopen(req,timeout=90) as r, open(MODEL,"wb") as f: f.write(r.read())

bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=MODEL)
scene=bpy.context.scene
armatures=[o for o in scene.objects if o.type=="ARMATURE"]
if not armatures: raise RuntimeError("Quaternius model has no armature")
arm=armatures[0]
gallop=next((a for a in bpy.data.actions if "gallop" in a.name.lower()),None)
if gallop is None:
    raise RuntimeError("Gallop clip missing; found: "+", ".join(a.name for a in bpy.data.actions))
arm.animation_data_create()
arm.animation_data.action=gallop
scene.frame_start=int(gallop.frame_range[0])
scene.frame_end=int(gallop.frame_range[1])

# Turn the model to a clean side-on flying profile, without creating or redrawing it.
root=bpy.data.objects.new("ReindeerSideOrientation",None)
scene.collection.objects.link(root)
for obj in list(bpy.context.selected_objects):
    if obj is root: continue
    obj.parent=root
    obj.matrix_parent_inverse=root.matrix_world.inverted()
root.rotation_euler.z=math.radians(90)

scene.render.engine="BLENDER_EEVEE_NEXT"
scene.render.resolution_x=512
scene.render.resolution_y=512
scene.render.resolution_percentage=100
scene.render.image_settings.file_format="PNG"
scene.render.image_settings.color_mode="RGBA"
scene.render.film_transparent=True
scene.render.resolution_percentage=100
scene.view_settings.view_transform="Standard"
scene.view_settings.look="Medium High Contrast"
scene.view_settings.exposure=0
scene.view_settings.gamma=1

# Remove any imported cameras/lights and compute a stable framing from the model.
for obj in list(scene.objects):
    if obj.type in {"CAMERA","LIGHT"}: bpy.data.objects.remove(obj,do_unlink=True)
scene.frame_set(scene.frame_start)
deps=bpy.context.evaluated_depsgraph_get()
def bounds():
    pts=[]
    for obj in scene.objects:
        if obj.type=="MESH":
            ev=obj.evaluated_get(deps)
            pts.extend([ev.matrix_world @ Vector(c) for c in ev.bound_box])
    if not pts: raise RuntimeError("No visible reindeer mesh")
    return Vector((min(v.x for v in pts),min(v.y for v in pts),min(v.z for v in pts))),Vector((max(v.x for v in pts),max(v.y for v in pts),max(v.z for v in pts)))
lo,hi=bounds()
center=(lo+hi)*.5
span=max(hi.x-lo.x,hi.y-lo.y,hi.z-lo.z)
# Camera looks from the side; its horizontal axis follows the deer's length.
cam_data=bpy.data.cameras.new("SpriteCamera")
cam=bpy.data.objects.new("SpriteCamera",cam_data);scene.collection.objects.link(cam)
cam.location=center+Vector((0,-span*3,0))
direction=center-cam.location
cam.rotation_euler=direction.to_track_quat("-Z","Y").to_euler()
cam.data.type="ORTHO";cam.data.ortho_scale=span*1.28
scene.camera=cam
light_data=bpy.data.lights.new("Key","AREA");light_data.energy=850;light_data.shape="DISK";light_data.size=span*2
light=bpy.data.objects.new("Key",light_data);scene.collection.objects.link(light)
light.location=center+Vector((-span,-span*1.8,span*2))
light.rotation_euler=(center-light.location).to_track_quat("-Z","Y").to_euler()
fill_data=bpy.data.lights.new("Fill","AREA");fill_data.energy=450;fill_data.size=span*2
fill=bpy.data.objects.new("Fill",fill_data);scene.collection.objects.link(fill)
fill.location=center+Vector((span,span,span))
fill.rotation_euler=(center-fill.location).to_track_quat("-Z","Y").to_euler()
if scene.world is None:\n    scene.world=bpy.data.worlds.new("SantaFlightWorld")\nscene.world.color=(0.8,0.8,0.8)

# Render evenly spaced frames from the real Gallop action.
frames=12
rendered=[]
for i in range(frames):
    f=round(scene.frame_start+(scene.frame_end-scene.frame_start)*i/frames)
    scene.frame_set(f)
    scene.render.filepath=f"/tmp/santa_reindeer_{i:02d}.png"
    bpy.ops.render.render(write_still=True)
    im=Image.open(scene.render.filepath).convert("RGBA")
    rendered.append(im)

# Use one common alpha crop so all frames keep the same registration.
boxes=[im.getchannel("A").getbbox() for im in rendered if im.getchannel("A").getbbox()]
if not boxes: raise RuntimeError("Rendered reindeer frames are fully transparent")
box=(min(b[0] for b in boxes),min(b[1] for b in boxes),max(b[2] for b in boxes),max(b[3] for b in boxes))
pad=12
box=(max(0,box[0]-pad),max(0,box[1]-pad),min(512,box[2]+pad),min(512,box[3]+pad))
for i,im in enumerate(rendered):
    crop=im.crop(box)
    # A consistent square canvas keeps the sprite aligned during the gallop cycle.
    side=max(crop.size)
    canvas=Image.new("RGBA",(side,side),(0,0,0,0))
    canvas.alpha_composite(crop,((side-crop.width)//2,(side-crop.height)//2))
    canvas=canvas.resize((384,384),Image.Resampling.LANCZOS)
    # This model's forward direction is opposite the game's leftward flight.
    canvas=canvas.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    canvas.save(os.path.join(ROOT,f"reindeer_gallop_{i}.png"),optimize=True)
print(f"Rendered {frames} Gallop frames from CC0 Quaternius model into {ROOT}")
