import bpy
import math
import os
import random
from mathutils import Vector, Matrix

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
MODELS = os.path.join(ROOT, "app", "src", "main", "assets", "models")
OUT = os.path.join(MODELS, "ramadan_dream_scene.glb")
BLEND_OUT = os.path.join(ROOT, "ramadan-dream-luxury-scene.blend")

# Start from a clean scene; all geometry remains real mesh/curve/text data.
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.meshes, bpy.data.curves, bpy.data.materials, bpy.data.actions):
    for block in list(datablocks):
        if block.users == 0:
            datablocks.remove(block)

def import_group(filename, label, scale, location):
    before = set(bpy.context.scene.objects)
    bpy.ops.import_scene.gltf(filepath=os.path.join(MODELS, filename))
    imported = [o for o in bpy.context.scene.objects if o not in before]
    root = bpy.data.objects.new(label + " • scene transform", None)
    bpy.context.scene.collection.objects.link(root)
    for obj in imported:
        world = obj.matrix_world.copy()
        obj.parent = root
        obj.matrix_parent_inverse = Matrix.Identity(4)
        obj.matrix_basis = world
    root.location = location
    root.scale = (scale, scale, scale)
    return root, imported

def pbr_material(name, color, metallic=0.0, roughness=0.35, emission=None):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*color, 1.0)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (*color, 1.0)
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if emission:
        if "Emission Color" in bsdf.inputs:
            bsdf.inputs["Emission Color"].default_value = (*emission, 1.0)
            bsdf.inputs["Emission Strength"].default_value = 3.0
        elif "Emission" in bsdf.inputs:
            bsdf.inputs["Emission"].default_value = (*emission, 1.0)
    return mat

def tint_mosque(objects):
    # Force the architecture into the intended rich emerald palette.
    # The source GLB uses textured material graphs that some glTF exporters
    # flatten incorrectly; use explicit PBR Principled factors for reliable color.
    palette = {
        "Limestone ashlar": ((0.018, 0.235, 0.135, 1.0), 0.24, 0.31),
        "Lead sheet": ((0.006, 0.105, 0.062, 1.0), 0.52, 0.23),
        "Dressed limestone": ((0.12, 0.39, 0.255, 1.0), 0.48, 0.24),
        "Dark interior": ((0.003, 0.018, 0.014, 1.0), 0.12, 0.22),
        "Wrought iron": ((0.018, 0.075, 0.052, 1.0), 0.72, 0.25),
        "Oak boarded door": ((0.095, 0.19, 0.105, 1.0), 0.22, 0.34),
        "Gilded metal": ((0.72, 0.43, 0.12, 1.0), 0.82, 0.2),
        "Window glass": ((0.006, 0.035, 0.026, 1.0), 0.28, 0.14),
        "Leaded quarry glass": ((0.012, 0.09, 0.06, 1.0), 0.35, 0.18),
        "White marble": ((0.16, 0.36, 0.24, 1.0), 0.35, 0.23),
        "Glazed geometric tiles": ((0.012, 0.24, 0.14, 1.0), 0.38, 0.2),
    }
    for obj in objects:
        if obj.type != "MESH":
            continue
        for slot_index, mat in enumerate(list(obj.data.materials)):
            if not mat:
                continue
            matched = next((v for key, v in palette.items() if key in mat.name), None)
            if not matched:
                continue
            color, metallic, roughness = matched
            # Make a dedicated material per source slot so all parts retain
            # separate PBR response while avoiding unsupported texture mixes.
            emerald_mat = mat.copy()
            emerald_mat.name = "Ramadan Emerald • " + mat.name
            emerald_mat.use_nodes = True
            nodes = emerald_mat.node_tree.nodes
            bsdf = nodes.get("Principled BSDF")
            if bsdf:
                base = bsdf.inputs.get("Base Color")
                if base:
                    for link in list(base.links):
                        emerald_mat.node_tree.links.remove(link)
                    base.default_value = color
                bsdf.inputs["Metallic"].default_value = metallic
                bsdf.inputs["Roughness"].default_value = roughness
                if "Coat Weight" in bsdf.inputs:
                    bsdf.inputs["Coat Weight"].default_value = 0.22
            obj.data.materials[slot_index] = emerald_mat

# The hero models are authored directly below as original Blender geometry.
# Do not import low-detail placeholder source meshes into the final render.
def make_empty(name, location=(0,0,0)):
    ob=bpy.data.objects.new(name,None)
    bpy.context.scene.collection.objects.link(ob)
    ob.location=location
    return ob

mosque_root=make_empty("Ramadan mosque • handcrafted master model")
tree_root=make_empty("Blessed tree • handcrafted master model")
tree_right_root=make_empty("Palm anchor • handcrafted master model")
cat_root=make_empty("Sleeping kitten • handcrafted master model")
lantern_left_root=make_empty("Left ornate lantern • handcrafted master model")
lantern_right_root=make_empty("Right ornate lantern • handcrafted master model")
mosque_objects=[]
tree_objects=[]
tree_right_objects=[]
cat_objects=[]
lantern_left_objects=[]
lantern_right_objects=[]

# Curved 3D leaf clusters with a closed, gently ridged profile.
def add_realistic_leaf_canopy(cx, cy, seed):
    rng=random.Random(seed)
    leaf_mats=[
        pbr_material("Foliage • deep emerald",(0.012,0.075,0.026),0.0,0.83),
        pbr_material("Foliage • forest green",(0.025,0.145,0.045),0.0,0.78),
        pbr_material("Foliage • fresh leaf",(0.075,0.235,0.065),0.0,0.73),
        pbr_material("Foliage • moonlit leaf",(0.19,0.36,0.095),0.0,0.70),
    ]
    verts=[]; faces=[]; mids=[]
    clusters=[(-0.70,0.0,2.38,0.78,0.55,0.52),(-0.20,0.0,2.66,0.86,0.62,0.58),
              (0.42,0.02,2.48,0.78,0.58,0.55),(-0.48,0.08,3.02,0.68,0.48,0.43),
              (0.20,0.05,3.04,0.70,0.48,0.44),(0.0,-0.34,2.25,0.72,0.50,0.42)]
    for ox,oy,oz,rx,ry,rz in clusters:
        for _ in range(145):
            while True:
                dx,dy,dz=(rng.uniform(-1,1) for _ in range(3))
                if dx*dx+dy*dy+dz*dz<=1: break
            center=Vector((cx+ox+dx*rx,cy+oy+dy*ry,oz+dz*rz))
            tangent=Vector((rng.uniform(-1,1),rng.uniform(-0.7,0.7),rng.uniform(-0.45,0.7))).normalized()
            side=tangent.cross(Vector((0,0,1)))
            if side.length<0.08: side=tangent.cross(Vector((0,1,0)))
            side.normalize()
            normal=tangent.cross(side).normalized()
            length=rng.uniform(0.115,0.205)
            width=length*rng.uniform(0.20,0.34)
            rings=[(0.0,0.0),(0.24,0.72),(0.52,1.0),(0.80,0.62),(1.0,0.0)]
            top=[]; bottom=[]
            for t,w in rings:
                spine=center+tangent*((t-0.5)*length)
                ridge=normal*(0.018*math.sin(math.pi*t))
                half=side*(width*w)
                top.extend([spine-half+ridge,spine+ridge+normal*0.006,spine+half+ridge])
                bottom.extend([spine-half-ridge*0.15-normal*0.004,spine-ridge*0.15-normal*0.004,spine+half-ridge*0.15-normal*0.004])
            base=len(verts)
            verts.extend([tuple(v) for v in top+bottom])
            for ri in range(4):
                q=ri*3
                faces.extend([(base+q,base+q+1,base+q+4,base+q+3),
                              (base+q+1,base+q+2,base+q+5,base+q+4),
                              (base+15+q+3,base+15+q+4,base+15+q+1,base+15+q),
                              (base+15+q+4,base+15+q+5,base+15+q+2,base+15+q+1)])
            for ri in range(4):
                for col in (0,2):
                    aa=base+ri*3+col
                    bb=base+(ri+1)*3+col
                    faces.append((aa,bb,bb+15,aa+15))
            mi=rng.choices(range(4),[22,42,27,9])[0]
            mids.extend([mi]*len(faces[-24:]))
    mesh=bpy.data.meshes.new("Botanical canopy • sculpted volumetric leaves")
    mesh.from_pydata(verts,[],faces)
    for mat in leaf_mats: mesh.materials.append(mat)
    mesh.update()
    ob=bpy.data.objects.new("Living broadleaf canopy • thousands of curved leaves",mesh)
    bpy.context.collection.objects.link(ob)
    # Assign rich but naturally varied leaf greens per closed leaf.
    face_index=0
    for mi in mids:
        if face_index<len(mesh.polygons):
            mesh.polygons[face_index].material_index=mi
        face_index+=1
    for poly in mesh.polygons:
        poly.use_smooth=True
    return ob

def make_branch(name, points, radii, material):
    curve=bpy.data.curves.new(name+" • shaped wood","CURVE")
    curve.dimensions="3D"; curve.resolution_u=16
    curve.bevel_depth=0.14; curve.bevel_resolution=5
    spline=curve.splines.new("BEZIER")
    spline.bezier_points.add(len(points)-1)
    for bp,co,r in zip(spline.bezier_points,points,radii):
        bp.co=co; bp.radius=r
        bp.handle_left_type="AUTO"; bp.handle_right_type="AUTO"
    ob=bpy.data.objects.new(name,curve)
    bpy.context.collection.objects.link(ob); ob.data.materials.append(material)
    return ob

bark=pbr_material("Tree • deep weathered bark",(0.105,0.043,0.018),0.0,0.92)
bark_light=pbr_material("Tree • raised warm bark",(0.22,0.095,0.035),0.0,0.88)
# One large old tree on the left: curved trunk, exposed roots and branching limbs.
make_branch("Sacred tree • main twisting trunk",[(-2.85,0.04,0.05),(-2.88,0.02,0.75),(-2.55,0.04,1.48),(-2.18,0.02,2.08),(-1.95,0.05,2.55)],[1.05,0.82,0.60,0.36,0.12],bark)
make_branch("Sacred tree • high banner anchor limb",[(-2.55,0.06,1.58),(-2.92,0.08,2.20),(-3.24,0.10,2.86),(-3.48,0.10,3.68)],[0.36,0.25,0.14,0.035],bark)
for i,pts in enumerate([
 [(-2.62,0.04,1.36),(-3.02,0.03,1.82),(-3.48,0.08,2.16),(-3.80,0.12,2.34)],
 [(-2.48,0.02,1.65),(-2.12,0.00,2.02),(-1.62,0.05,2.30),(-1.34,0.06,2.52)],
 [(-2.20,0.02,2.02),(-2.45,0.10,2.48),(-2.63,0.15,2.82),(-2.72,0.18,3.03)],
 [(-2.03,0.05,2.36),(-1.72,0.12,2.68),(-1.42,0.18,2.91),(-1.18,0.20,3.02)],
]):
    make_branch("Sacred tree • spreading limb %02d"%i,pts,[0.52,0.38,0.20,0.035],bark)
for i,pts in enumerate([
 [(-2.86,0.06,0.12),(-3.12,0.02,0.20),(-3.42,-0.05,0.10)],
 [(-2.86,0.06,0.12),(-2.62,-0.12,0.18),(-2.38,-0.22,0.08)],
 [(-2.84,0.08,0.10),(-2.98,0.28,0.15),(-3.16,0.42,0.07)],
]):
    make_branch("Sacred tree • exposed root %02d"%i,pts,[0.35,0.18,0.025],bark_light)
add_realistic_leaf_canopy(-2.45,-0.02,1201)

# A smaller palm at the right edge anchors the far end of the Ramadan banner.
make_branch("Right palm • tapered trunk",[(2.95,0.12,0.02),(2.98,0.12,1.05),(3.04,0.10,2.18),(3.00,0.08,3.22)],[0.55,0.43,0.30,0.20],bark)
palm_green=pbr_material("Palm • deep green fronds",(0.045,0.20,0.075),0.0,0.72)
for fi in range(9):
    angle=math.tau*fi/9
    dx,dy=math.cos(angle),math.sin(angle)
    pts=[(3.00,0.08,2.66),(3.00+dx*0.42,0.08+dy*0.38,3.02),
         (3.00+dx*0.92,0.08+dy*0.80,2.92),(3.00+dx*1.26,0.08+dy*1.02,2.55)]
    make_branch("Right palm • arching frond %02d"%fi,pts,[0.18,0.14,0.075,0.006],palm_green)
    # Paired narrow leaflets along each frond are true 3D tapered blades.
    for k in range(1,9):
        t=k/10
        px=3.00+dx*(0.42+0.84*t); py=0.08+dy*(0.38+0.64*t); pz=3.55-0.63*t
        for sign in (-1,1):
            side_x=-dy*sign; side_y=dx*sign
            make_branch("Right palm • leaflet",[(px,py,pz),(px+side_x*0.15,py+side_y*0.15,pz-0.10),(px+side_x*0.27,py+side_y*0.27,pz-0.24)],[0.05,0.035,0.002],palm_green)
# Warm gold, emerald textile and night-ground materials.
gold = pbr_material("Ramadan • brushed antique gold", (0.72, 0.39, 0.095), 0.82, 0.22)
gold_light = pbr_material("Ramadan • engraved gold", (0.94, 0.68, 0.25), 0.72, 0.2)
emerald = pbr_material("Ramadan • deep emerald silk", (0.012, 0.18, 0.105), 0.08, 0.48)
night_ground = pbr_material("Ramadan • midnight garden stone", (0.012, 0.035, 0.029), 0.18, 0.34)
flame_mat = pbr_material("Ramadan • living amber flame", (1.0, 0.19, 0.018), 0.0, 0.25, (1.0, 0.13, 0.008))

# Bespoke sleeping ginger-and-cream kitten, sculpted as separate organic 3D forms.
cat_cream=pbr_material("Kitten • warm cream coat",(0.83,0.66,0.48),0.0,0.92)
cat_white=pbr_material("Kitten • ivory muzzle and paws",(0.97,0.90,0.78),0.0,0.92)
cat_ginger=pbr_material("Kitten • soft ginger patches",(0.53,0.23,0.075),0.0,0.88)
cat_pink=pbr_material("Kitten • muted rose nose and ears",(0.60,0.24,0.22),0.0,0.82)
cat_dark=pbr_material("Kitten • closed eyelids",(0.035,0.016,0.012),0.0,0.82)
def kitten_sphere(name,loc,scale,mat,rotation=(0,0,0)):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=40,ring_count=24,location=loc)
    ob=bpy.context.object; ob.name=name; ob.scale=scale; ob.rotation_euler=rotation
    bpy.ops.object.shade_smooth(); ob.data.materials.append(mat); ob.parent=cat_root
    return ob
# Low curled body, gently tucked head, tiny ears rather than upright rabbit-like ears.
kitten_sphere("Kitten • curled body",(-2.55,-1.62,0.205),(0.48,0.28,0.205),cat_cream)
kitten_sphere("Kitten • ginger saddle patch",(-2.69,-1.61,0.355),(0.29,0.22,0.055),cat_ginger)
kitten_sphere("Kitten • soft chest",( -2.24,-1.72,0.19),(0.23,0.22,0.17),cat_white)
kitten_sphere("Kitten • resting head",(-2.14,-1.53,0.315),(0.235,0.205,0.185),cat_ginger)
kitten_sphere("Kitten • muzzle left",(-1.98,-1.686,0.265),(0.105,0.09,0.075),cat_white)
kitten_sphere("Kitten • muzzle right",(-2.09,-1.686,0.265),(0.105,0.09,0.075),cat_white)
kitten_sphere("Kitten • pink nose",(-1.94,-1.765,0.284),(0.025,0.018,0.018),cat_pink)
for side in (-1,1):
    ear=kitten_sphere("Kitten • small rounded ear",(-2.25+side*0.19,-1.51,0.468),(0.075,0.065,0.094),cat_ginger,(0,side*math.radians(-18),side*math.radians(8)))
    kitten_sphere("Kitten • inner ear",(-2.25+side*0.19,-1.565,0.475),(0.038,0.013,0.050),cat_pink)
    # Closed eyelid follows the downward slope of a sleeping face.
    eyelid=make_branch("Kitten • closed eyelid", [(-2.10+side*0.10,-1.724,0.342),(-2.055+side*0.10,-1.735,0.330),(-2.01+side*0.10,-1.724,0.342)],[0.08,0.10,0.05],cat_dark)
    eyelid.parent=cat_root
for x in (-2.35,-2.06):
    kitten_sphere("Kitten • tucked front paw",(x,-1.78,0.10),(0.13,0.10,0.075),cat_white)
    kitten_sphere("Kitten • hind paw",(x-0.22,-1.47,0.09),(0.12,0.095,0.07),cat_cream)
# Three delicate whiskers on each side, visible in close inspection.
for side in (-1,1):
    for k in range(3):
        z=0.26+k*0.018
        whisker=make_branch("Kitten • whisker", [(-2.01,-1.78,z),(-2.01+side*0.15,-1.79,z+0.025-k*0.012),(-2.01+side*0.23,-1.78,z+0.03-k*0.016)],[0.06,0.04,0.004],cat_white)
        whisker.parent=cat_root
tail_curve=bpy.data.curves.new("Kitten • curling tail","CURVE")
tail_curve.dimensions="3D"; tail_curve.bevel_depth=0.055; tail_curve.bevel_resolution=6
sp=tail_curve.splines.new("BEZIER"); sp.bezier_points.add(4)
for bp,co,r in zip(sp.bezier_points,[(-2.92,-1.58,0.19),(-3.16,-1.52,0.25),(-3.22,-1.34,0.39),(-3.05,-1.23,0.41),(-2.94,-1.34,0.31)],[1.0,0.95,0.85,0.7,0.25]):
    bp.co=co; bp.radius=r; bp.handle_left_type="AUTO"; bp.handle_right_type="AUTO"
tail=bpy.data.objects.new("Kitten • softly curled tail",tail_curve)
bpy.context.collection.objects.link(tail); tail.data.materials.append(cat_ginger); tail.parent=cat_root

# Hand-built architectural facade layer: custom meshwork authored in Blender
# to enrich the imported massing with a coherent, inspectable 3D entrance.
def add_box(name, location, scale, material, bevel=0.0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=location)
    obj=bpy.context.object
    obj.name=name
    obj.dimensions=scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    obj.data.materials.append(material)
    if bevel:
        mod=obj.modifiers.new("Hand-finished stone edges","BEVEL")
        mod.width=bevel
        mod.segments=3
        obj.modifiers.new("Facade weighted normals","WEIGHTED_NORMAL")
    return obj

def add_arch_outline(name, cx, y, base_z, width, spring_z, crown_z, material, thickness=0.018):
    # A true 3D extruded curve following the horseshoe-like pointed Islamic arch.
    points=[(-width/2,base_z),(-width/2,spring_z)]
    half=width/2
    for i in range(25):
        t=i/24
        x=-half+2*half*t
        z=spring_z+(crown_z-spring_z)*math.sin(math.pi*t)**0.78
        points.append((x,z))
    points.append((width/2,base_z))
    curve=bpy.data.curves.new(name+" • carved profile","CURVE")
    curve.dimensions="3D"
    curve.bevel_depth=thickness
    curve.bevel_resolution=4
    spline=curve.splines.new("POLY")
    spline.points.add(len(points)-1)
    for p,(x,z) in zip(spline.points,points):
        p.co=(cx+x,y,z,1)
    obj=bpy.data.objects.new(name,curve)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(material)
    return obj

# Main entrance: recessed double door, layered pointed arch, pilasters and gold archivolt.
portal_y=-0.82
add_box("Custom mosque • recessed emerald double door",(0,portal_y,0.57),(0.70,0.055,0.94),emerald,0.025)
add_box("Custom mosque • door central seam",(0,portal_y-0.034,0.57),(0.012,0.012,0.88),gold,0.003)
for side in (-1,1):
    x=side*0.405
    add_box("Custom mosque • carved entrance pilaster",(x,portal_y-0.025,0.60),(0.105,0.09,1.18),gold,0.018)
    add_box("Custom mosque • pilaster emerald inset",(x,portal_y-0.078,0.61),(0.052,0.012,0.91),emerald,0.008)
    for z in (0.18,0.36,0.88,1.08):
        add_box("Custom mosque • pilaster gold collar",(x,portal_y-0.09,z),(0.13,0.025,0.025),gold_light,0.006)
add_arch_outline("Custom mosque • outer gold pointed archivolt",0,portal_y-0.085,0.08,0.98,0.83,1.38,gold_light,0.026)
add_arch_outline("Custom mosque • inner emerald arch reveal",0,portal_y-0.095,0.13,0.78,0.78,1.25,emerald,0.018)
add_arch_outline("Custom mosque • inner gilded pinstripe",0,portal_y-0.112,0.17,0.69,0.76,1.19,gold,0.009)
# Door panels and eight raised brass studs provide actual relief, not a flat texture.
for side in (-1,1):
    add_box("Custom mosque • carved door panel",(side*0.17,portal_y-0.045,0.59),(0.22,0.018,0.65),gold,0.012)
    add_box("Custom mosque • inset door panel",(side*0.17,portal_y-0.058,0.59),(0.19,0.012,0.62),emerald,0.01)
    for z in (0.36,0.59,0.82):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=8,radius=0.018,location=(side*0.17,portal_y-0.078,z))
        stud=bpy.context.object
        stud.name="Custom mosque • brass door rosette"
        stud.scale=(1.0,0.35,1.0)
        stud.data.materials.append(gold_light)
# Small geometric star medallions flanking the portal.
for x in (-0.62,0.62):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=24,ring_count=12,radius=0.075,location=(x,portal_y-0.06,0.82))
    med=bpy.context.object
    med.name="Custom mosque • facade medallion"
    med.scale=(1.0,0.22,1.0)
    med.data.materials.append(gold)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=8,radius=0.026,location=(x,portal_y-0.085,0.82))
    center=bpy.context.object
    center.name="Custom mosque • medallion center"
    center.scale=(1.0,0.25,1.0)
    center.data.materials.append(gold_light)



# Full handcrafted mosque massing, domes and twin ornamental minarets.
stone=pbr_material("Mosque • warm carved limestone",(0.30,0.22,0.13),0.18,0.34)
stone_light=pbr_material("Mosque • illuminated sandstone",(0.62,0.43,0.22),0.28,0.30)
window_dark=pbr_material("Mosque • deep arched window glass",(0.004,0.022,0.025),0.22,0.16)
window_glow=pbr_material("Mosque • warm interior glow",(1.0,0.45,0.12),0.0,0.28,(1.0,0.30,0.055))
emerald_glaze=pbr_material("Mosque • glazed emerald tile",(0.012,0.12,0.073),0.42,0.24)
def add_cylinder(name,loc,radius,depth,mat,vertices=48,radius_top=None,bevel=0.0):
    if radius_top is None:
        bpy.ops.mesh.primitive_cylinder_add(vertices=vertices,radius=radius,depth=depth,location=loc)
    else:
        bpy.ops.mesh.primitive_cone_add(vertices=vertices,radius1=radius,radius2=radius_top,depth=depth,location=loc)
    ob=bpy.context.object; ob.name=name; ob.data.materials.append(mat)
    for p in ob.data.polygons:
        if len(p.vertices)==4: p.use_smooth=True
    if bevel:
        mod=ob.modifiers.new("Soft carved bevel","BEVEL"); mod.width=bevel; mod.segments=3
        ob.modifiers.new("Architectural weighted normals","WEIGHTED_NORMAL")
    return ob

def add_arch_panel(name,cx,y,base,width,spring,crown,mat):
    pts=[(cx-width/2,base)]
    pts.append((cx-width/2,spring))
    for i in range(25):
        t=i/24
        pts.append((cx-width/2+width*t,spring+(crown-spring)*math.sin(math.pi*t)))
    pts.append((cx+width/2,base))
    center=(cx,(base+crown)/2)
    verts=[(x,y,z) for x,z in pts]+[(center[0],y,center[1])]
    faces=[]
    c=len(pts)
    for i in range(len(pts)):
        faces.append((c,i,(i+1)%len(pts)))
    mesh=bpy.data.meshes.new(name+" • arched glazing mesh")
    mesh.from_pydata(verts,[],faces); mesh.materials.append(mat); mesh.update()
    ob=bpy.data.objects.new(name,mesh); bpy.context.collection.objects.link(ob)
    # Reverse-facing duplicate keeps the inset visible from either side.
    back_mesh=mesh.copy(); back_mesh.name=name+" • reverse glazing"
    for poly in back_mesh.polygons: poly.flip()
    back=bpy.data.objects.new(name+" • reverse face",back_mesh); bpy.context.collection.objects.link(back)
    return ob

def add_arch_window(name,cx,y,base,width,spring,crown):
    add_arch_panel(name+" • dark inset",cx,y,base,width*0.82,spring,crown-0.035,window_dark)
    add_arch_outline(name+" • outer brass moulding",cx,y-0.018,base,width,spring,crown,gold_light,0.018)
    add_arch_outline(name+" • inner emerald reveal",cx,y-0.025,base+0.04,width*0.88,spring,crown-0.06,emerald_glaze,0.010)
    # Vertical mullion and a small transom grille.
    add_box(name+" • central mullion",(cx,y-0.035,(base+crown)*0.5),(0.014,0.018,crown-base-0.12),gold,0.004)
    add_box(name+" • lower transom",(cx,y-0.036,base+(crown-base)*0.42),(width*0.70,0.018,0.012),gold_light,0.003)
    for dx in (-width*0.25,width*0.25):
        add_box(name+" • decorative grille",(cx+dx,y-0.04,base+0.24),(0.012,0.016,0.34),gold,0.003)

# Broad plinth and main prayer hall; dimensional stone courses on every visible side.
add_box("Mosque • lower marble plinth",(0,0.02,0.13),(3.28,1.88,0.24),stone_light,0.035)
add_box("Mosque • emerald foundation course",(0,0.02,0.29),(3.12,1.74,0.12),emerald_glaze,0.018)
add_box("Mosque • main prayer hall walls",(0,0.02,0.91),(2.92,1.52,1.22),stone,0.035)
add_box("Mosque • front emerald cladding",(0,-0.755,0.92),(2.82,0.035,1.18),emerald_glaze,0.012)
# Three horizontal carved cornices wrap the entire volume.
for z,w,d,mat in [(1.49,3.02,1.62,gold),(1.55,3.10,1.70,stone_light),(0.42,3.00,1.62,gold_light)]:
    add_box("Mosque • continuous carved cornice",(0,0.02,z),(w,d,0.055),mat,0.012)
# Side buttresses and decorative pilasters add believable wall depth.
for x in (-1.34,-0.98,0.98,1.34):
    add_box("Mosque • front pilaster",(x,-0.795,0.94),(0.075,0.09,1.12),stone_light,0.012)
    add_box("Mosque • gold pilaster capital",(x,-0.845,1.43),(0.12,0.035,0.055),gold_light,0.008)
    add_box("Mosque • gold pilaster base",(x,-0.845,0.43),(0.12,0.035,0.055),gold_light,0.008)
# Two large side windows and ornamental side panels.
for x in (-0.98,0.98):
    add_arch_window("Mosque • front lancet window",x,-0.805,0.48,0.40,1.02,1.36)
    add_box("Mosque • carved spandrel",(x,-0.822,1.405),(0.52,0.025,0.045),gold,0.008)
# Smaller side elevations have paired recessed windows on both faces.
for side in (-1,1):
    sx=side*1.475
    for yy in (-0.42,0.38):
        add_arch_panel("Mosque • side window",0,0,0.56,0.32,1.00,1.28,window_dark) if False else None
        add_box("Mosque • side window recess",(sx,yy,0.95),(0.03,0.34,0.70),window_dark,0.01)
        add_box("Mosque • side window gold sill",(sx+side*0.025,yy,0.58),(0.045,0.40,0.035),gold_light,0.006)
# Low roof parapet with repeated gilded finials.
for x in [i*0.22 for i in range(-6,7)]:
    add_cylinder("Mosque • parapet finial",(x,-0.70,1.66),0.025,0.14,gold_light,16,radius_top=0.006)
# Tall central drum with arched openings.
add_cylinder("Mosque • central dome drum",(0,0.02,1.78),0.76,0.42,emerald_glaze,64)
for i in range(12):
    ang=math.tau*i/12
    x=0.69*math.cos(ang); y=0.02+0.69*math.sin(ang)
    add_arch_panel("Mosque • drum lancet %02d"%i,x,y-0.03,1.68,0.10,1.86,1.97,window_glow)
# Hemispherical emerald dome with raised gold ribs and a finial.
def add_dome(name,cx,cy,base_z,rx,ry,height,mat,rib_mat=None):
    verts=[]; faces=[]; rings=18; segs=64
    for j in range(rings+1):
        t=(math.pi/2)*j/rings
        rr=math.cos(t); zz=math.sin(t)
        for i in range(segs):
            a=math.tau*i/segs
            verts.append((cx+rx*rr*math.cos(a),cy+ry*rr*math.sin(a),base_z+height*zz))
    for j in range(rings):
        for i in range(segs):
            a=j*segs+i; b=j*segs+(i+1)%segs
            faces.append((a,b,b+segs,a+segs))
    faces.append(tuple(range(segs-1,-1,-1)))
    mesh=bpy.data.meshes.new(name+" • lathed hemisphere")
    mesh.from_pydata(verts,[],faces); mesh.materials.append(mat); mesh.update()
    ob=bpy.data.objects.new(name,mesh); bpy.context.collection.objects.link(ob)
    for p in mesh.polygons: p.use_smooth=True
    if rib_mat:
        for i in range(16):
            a=math.tau*i/16
            pts=[]
            for j in range(13):
                t=(math.pi/2)*j/12
                pts.append((cx+rx*math.cos(t)*math.cos(a),cy+ry*math.cos(t)*math.sin(a),base_z+height*math.sin(t)))
            make_branch(name+" • gold meridian rib",pts,[0.14]+[0.07]*11+[0.02],rib_mat)
    add_cylinder(name+" • gold neck",(cx,cy,base_z+height+0.045),0.035,0.12,gold,24,radius_top=0.018)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=20,ring_count=12,radius=0.045,location=(cx,cy,base_z+height+0.13))
    fin=bpy.context.object; fin.name=name+" • finial orb"; fin.scale=(0.55,0.55,1.0); fin.data.materials.append(gold_light)
    add_cylinder(name+" • crescent pin",(cx,cy,base_z+height+0.24),0.012,0.18,gold_light,16,radius_top=0.004)
    return ob
add_dome("Mosque • grand emerald central dome",0,0.02,1.98,0.73,0.61,0.77,emerald_glaze,gold_light)
# Four smaller semi-domes create the cascading roofline from the reference.
for x in (-1.03,1.03):
    add_dome("Mosque • front half-dome",x,-0.18,1.54,0.36,0.32,0.31,emerald_glaze,gold)
    add_dome("Mosque • rear roof dome",x,0.48,1.54,0.32,0.31,0.29,emerald_glaze,gold)
# Two tall, separately modelled minarets with galleries, balustrades, slit windows and pointed caps.
def add_minaret(name,x,y,height=4.0):
    add_cylinder(name+" • stepped stone base",(x,y,0.24),0.25,0.42,stone_light,48,radius_top=0.19,bevel=0.012)
    add_cylinder(name+" • emerald base collar",(x,y,0.48),0.20,0.10,emerald_glaze,48)
    add_cylinder(name+" • lower shaft",(x,y,1.35),0.145,1.72,stone_light,48,radius_top=0.12)
    add_cylinder(name+" • shaft emerald inset",(x,y,1.40),0.149,1.55,emerald_glaze,48,radius_top=0.122)
    add_cylinder(name+" • shaft gold rings",(x,y,2.05),0.158,0.045,gold_light,48)
    # First projecting muqarnas-like gallery.
    add_cylinder(name+" • gallery deck",(x,y,2.28),0.245,0.12,stone_light,48)
    add_cylinder(name+" • gallery gold rim",(x,y,2.36),0.25,0.035,gold,48)
    for i in range(16):
        a=math.tau*i/16
        px=x+0.218*math.cos(a); py=y+0.218*math.sin(a)
        add_cylinder(name+" • gallery baluster",(px,py,2.49),0.018,0.24,gold_light,12,radius_top=0.011)
    add_cylinder(name+" • gallery handrail",(x,y,2.62),0.245,0.035,gold_light,48)
    add_cylinder(name+" • upper shaft",(x,y,3.07),0.105,0.88,stone_light,48,radius_top=0.082)
    add_cylinder(name+" • upper emerald sleeve",(x,y,3.08),0.108,0.76,emerald_glaze,48,radius_top=0.084)
    add_cylinder(name+" • crown collar",(x,y,3.53),0.135,0.10,gold_light,48,radius_top=0.105)
    add_cylinder(name+" • pointed roof",(x,y,3.82),0.125,0.52,emerald_glaze,48,radius_top=0.006)
    add_cylinder(name+" • gold apex",(x,y,4.12),0.014,0.11,gold_light,16,radius_top=0.002)
    # Recessed slit windows around the lower drum, with gold surrounds.
    for i in range(8):
        a=math.tau*i/8
        px=x+0.147*math.cos(a); py=y+0.147*math.sin(a)
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=10,radius=0.055,location=(px,py,1.58))
        slit=bpy.context.object; slit.name=name+" • arched slit glass"; slit.scale=(0.50,0.30,1.45); slit.data.materials.append(window_glow)
    return
add_minaret("Left • ornate minaret",-1.67,0.32)
add_minaret("Right • ornate minaret",1.67,0.32)
# Facade lantern glow, fluted column details and arabesque geometric relief.
for x in (-1.20,-0.56,0.56,1.20):
    add_cylinder("Mosque • engaged front column",(x,-0.85,0.94),0.042,1.03,stone_light,24)
    add_cylinder("Mosque • column gold capital",(x,-0.85,1.45),0.075,0.08,gold_light,24)
    add_cylinder("Mosque • column gold base",(x,-0.85,0.45),0.072,0.07,gold,24)
for x in (-0.72,0.72):
    for z in (0.62,0.90,1.18):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=8,radius=0.022,location=(x,-0.94,z))
        stud=bpy.context.object; stud.name="Mosque • golden facade rivet"; stud.scale=(1,0.3,1); stud.data.materials.append(gold_light)


# A softly reflective, hero-sized courtyard plane; it must not dominate Filament auto-framing.
bpy.ops.mesh.primitive_plane_add(size=8.6, location=(0, 0, -0.018))
ground = bpy.context.object
ground.name = "Midnight courtyard • ground"
ground.data.materials.append(night_ground)

# Reflective hand-laid courtyard: individually separated stone slabs in one mesh.
pavers=[
 pbr_material("Courtyard • midnight marble",(0.025,0.065,0.075),0.22,0.19),
 pbr_material("Courtyard • blue-black marble",(0.012,0.035,0.052),0.26,0.16),
 pbr_material("Courtyard • deep teal stone",(0.018,0.080,0.070),0.18,0.22),
 pbr_material("Courtyard • warm reflection stone",(0.10,0.065,0.040),0.20,0.20),
]
tile_verts=[]; tile_faces=[]; tile_ids=[]
cols,rows=18,12
xmin,xmax=-3.95,3.95
ymin,ymax=-2.85,1.85
tw=(xmax-xmin)/cols; th=(ymax-ymin)/rows
for row in range(rows):
    for col in range(cols):
        x0=xmin+col*tw+0.012; x1=xmin+(col+1)*tw-0.012
        y0=ymin+row*th+0.012; y1=ymin+(row+1)*th-0.012
        b=len(tile_verts)
        tile_verts.extend([(x0,y0,0.006),(x1,y0,0.006),(x1,y1,0.006),(x0,y1,0.006)])
        tile_faces.append((b,b+1,b+2,b+3))
        tile_ids.append((col*3+row*5+(row%2)*7)%4)
tile_mesh=bpy.data.meshes.new("Courtyard • individually laid reflective marble slabs")
tile_mesh.from_pydata(tile_verts,[],tile_faces)
for m in pavers: tile_mesh.materials.append(m)
tile_mesh.update()
tile_obj=bpy.data.objects.new("Courtyard • reflective geometric paving",tile_mesh)
bpy.context.collection.objects.link(tile_obj)
for poly,mi in zip(tile_mesh.polygons,tile_ids): poly.material_index=mi

# Low flower beds along both edges, with stems, leaves and clustered ivory blossoms.
flower_green=pbr_material("Garden • dark glossy leaves",(0.018,0.105,0.035),0.0,0.78)
petal_mat=pbr_material("Garden • ivory flower petals",(0.94,0.86,0.68),0.0,0.72)
petal_gold=pbr_material("Garden • amber flower centres",(0.98,0.58,0.12),0.0,0.58)
flower_rng=random.Random(90217)
for side in (-1,1):
    for idx in range(25):
        x=side*flower_rng.uniform(2.05,3.72)
        y=flower_rng.uniform(-2.52,-0.85)
        z=0.05
        stem_height=flower_rng.uniform(0.10,0.22)
        stem=make_branch("Garden • fine flower stem",[(x,y,z),(x+flower_rng.uniform(-0.04,0.04),y, z+stem_height)],[0.035,0.012],flower_green)
        for leaf_side in (-1,1):
            leaf=make_branch("Garden • pointed plant leaf",[(x,y,z+stem_height*0.35),(x+leaf_side*0.11,y,z+stem_height*0.55),(x+leaf_side*0.16,y,z+stem_height*0.58)],[0.05,0.035,0.002],flower_green)
        top=(x,y,z+stem_height)
        for petal in range(6):
            a=math.tau*petal/6
            px=x+0.055*math.cos(a); py=y+0.055*math.sin(a)
            bpy.ops.mesh.primitive_uv_sphere_add(segments=12,ring_count=8,radius=0.034,location=(px,py,top[2]))
            ob=bpy.context.object; ob.name="Garden • ivory blossom petal"
            ob.scale=(1.0,0.72,0.42); ob.data.materials.append(petal_mat)
        bpy.ops.mesh.primitive_uv_sphere_add(segments=12,ring_count=8,radius=0.025,location=(x,y,top[2]+0.01))
        center=bpy.context.object; center.name="Garden • golden blossom centre"; center.data.materials.append(petal_gold)

# A physically modelled rope and seven cloth pennants, one letter per pennant.
curve = bpy.data.curves.new("Gold rope • rounded cord", "CURVE")
curve.dimensions = "3D"
curve.bevel_depth = 0.012
curve.bevel_resolution = 4
spline = curve.splines.new("BEZIER")
spline.bezier_points.add(2)
for bp, co in zip(spline.bezier_points, [(-3.40, -0.78, 3.92), (0, -0.78, 3.66), (3.00, -0.78, 3.62)]):
    bp.co = co
    bp.handle_left_type = "AUTO"
    bp.handle_right_type = "AUTO"
rope = bpy.data.objects.new("Gold rope • Ramadan banners", curve)
bpy.context.collection.objects.link(rope)
rope.data.materials.append(gold)

def make_flag(index, letter, x):
    width, height = 0.43, 0.49
    nx, nz = 12, 14
    verts, faces = [], []
    for iz in range(nz + 1):
        v = iz / nz
        for ix in range(nx + 1):
            u = ix / nx
            # Real cloth curvature and a gently scalloped lower edge.
            wave = 0.055 * math.sin(u * math.pi * 2.2 + index * 0.7) * v
            sag = 0.055 * math.sin(u * math.pi)
            z = (3.66 + 0.26 * min(1.0,abs(x)/3.40)) - v * 0.62 + sag * v
            verts.append((x + (u - 0.5) * width, -0.80 + wave, z))
    for iz in range(nz):
        for ix in range(nx):
            a = iz * (nx + 1) + ix
            faces.append((a, a + 1, a + nx + 2, a + nx + 1))
    mesh = bpy.data.meshes.new("Silk weave mesh")
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    obj = bpy.data.objects.new("Emerald silk pennant %02d" % index, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(emerald)
    solid = obj.modifiers.new("Silk thickness", "SOLIDIFY")
    solid.thickness = 0.006
    bevel = obj.modifiers.new("Soft cloth edges", "BEVEL")
    bevel.width = 0.008
    bevel.segments = 2
    # Subtle cloth sway around its suspension point.
    obj.keyframe_insert(data_path="rotation_euler", frame=1)
    obj.rotation_euler.y = math.radians(3.0)
    obj.keyframe_insert(data_path="rotation_euler", frame=20)
    obj.rotation_euler.y = math.radians(-3.0)
    obj.keyframe_insert(data_path="rotation_euler", frame=40)
    obj.rotation_euler.y = math.radians(3.0)
    obj.keyframe_insert(data_path="rotation_euler", frame=60)
    text_curve = bpy.data.curves.new("Gold Ramadan lettering", "FONT")
    text_curve.body = letter
    text_curve.align_x = "CENTER"
    text_curve.align_y = "CENTER"
    text_curve.size = 0.285
    text_curve.extrude = 0.004
    text_curve.bevel_depth = 0.0015
    text_obj = bpy.data.objects.new("Gold lettering • " + letter, text_curve)
    bpy.context.collection.objects.link(text_obj)
    text_obj.location = (x, -0.82, 3.58 - height * 0.50)
    text_obj.rotation_euler = (math.radians(90), 0, 0)
    text_obj.data.materials.append(gold_light)


# One broad central embroidered Ramadan banner, with smaller ornamental side pennants.
def make_hero_banner():
    width,height=2.35,0.70; nx,nz=32,18
    verts=[]; faces=[]
    for iz in range(nz+1):
        v=iz/nz
        for ix in range(nx+1):
            u=ix/nx
            x=(u-0.5)*width
            wave=0.035*math.sin(u*math.tau*2.0)*v
            sag=0.065*math.sin(math.pi*u)
            z=3.66-v*height+sag*v
            verts.append((x,-0.835+wave,z))
    for iz in range(nz):
        for ix in range(nx):
            a=iz*(nx+1)+ix
            faces.append((a,a+1,a+nx+2,a+nx+1))
    mesh=bpy.data.meshes.new("Central Ramadan banner • woven cloth")
    mesh.from_pydata(verts,[],faces); mesh.materials.append(emerald); mesh.update()
    cloth=bpy.data.objects.new("Central embroidered banner • RAMADAN",mesh)
    bpy.context.collection.objects.link(cloth)
    solid=cloth.modifiers.new("Woven banner thickness","SOLIDIFY"); solid.thickness=0.012
    # Cloth sways gently while the top edge remains fixed to the rope.
    for frame,rot in [(1,0),(16,math.radians(2.0)),(32,math.radians(-2.0)),(48,math.radians(1.2)),(60,0)]:
        cloth.rotation_euler.y=rot; cloth.keyframe_insert(data_path="rotation_euler",frame=frame)
    # Gold embroidered border rails along the edges.
    for side in (-1,1):
        x=side*width/2
        make_branch("Banner • gold embroidered side border",[(x,-0.86,3.66),(x,-0.86,3.30),(x,-0.86,2.96)],[0.10,0.08,0.02],gold_light)
    make_branch("Banner • gold lower embroidered border",[(-width/2,-0.86,2.96),(0,-0.86,2.90),(width/2,-0.86,2.96)],[0.07,0.09,0.07],gold_light)
    text_curve=bpy.data.curves.new("Banner lettering • RAMADAN","FONT")
    text_curve.body="РАМАДАН"; text_curve.align_x="CENTER"; text_curve.align_y="CENTER"
    text_curve.size=0.43; text_curve.extrude=0.008; text_curve.bevel_depth=0.002
    text_obj=bpy.data.objects.new("Banner • raised golden РАМАДАН lettering",text_curve)
    bpy.context.collection.objects.link(text_obj)
    text_obj.location=(0,-0.87,3.30); text_obj.rotation_euler=(math.radians(90),0,0); text_obj.data.materials.append(gold_light)
    # Decorative crescent medallions at both ends of the main banner.
    for x in (-0.94,0.94):
        bpy.ops.mesh.primitive_torus_add(major_segments=32,minor_segments=8,major_radius=0.085,minor_radius=0.012,location=(x,-0.875,3.32),rotation=(math.radians(90),0,0))
        ring=bpy.context.object; ring.name="Banner • gold crescent medallion rim"; ring.data.materials.append(gold)
make_hero_banner()
# Smaller side pennants remain physically tied to the same curved suspension rope.
for i,x in enumerate((-2.55,-2.05,2.05,2.55)):
    make_flag(i,"✦",x)
# Gold tie loops physically join the rope to the branch and palm anchors.
make_branch("Banner • left anchor tie",[(-3.40,-0.78,3.92),(-3.43,-0.82,3.76),(-3.46,-0.74,3.64)],[0.55,0.30,0.08],gold_light)
make_branch("Banner • right anchor tie",[(3.00,-0.78,3.62),(3.05,-0.82,3.48),(3.06,-0.74,3.40)],[0.55,0.30,0.08],gold_light)

# Extruded crescent mesh and a five-point star: actual 3D objects, not sprites.
def extruded_polygon(name, points, depth, material, location):
    count = len(points)
    verts = [(x, y, -depth/2) for x, y in points] + [(x, y, depth/2) for x, y in points]
    faces = [tuple(range(count-1, -1, -1)), tuple(range(count, count*2))]
    for i in range(count):
        j = (i + 1) % count
        faces.append((i, j, j + count, i + count))
    mesh = bpy.data.meshes.new(name + " • solid mesh")
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.location = location
    obj.data.materials.append(material)
    bevel = obj.modifiers.new("Polished rounded edges", "BEVEL")
    bevel.width = 0.025
    bevel.segments = 4
    obj.modifiers.new("Weighted corner normals", "WEIGHTED_NORMAL")
    return obj

# Build the crescent as a ruled solid ribbon, not a concave n-gon (prevents bad triangulation).
def add_crescent_solid(name,outer_radius,inner_radius,offset,depth,material,location):
    segs=64; verts=[]; faces=[]
    for layer in (-depth/2,depth/2):
        for i in range(segs+1):
            a=math.radians(52+i*(256/segs))
            verts.append((outer_radius*math.cos(a),outer_radius*math.sin(a),layer))
            verts.append((offset+inner_radius*math.cos(a),inner_radius*math.sin(a),layer))
    per_layer=(segs+1)*2
    for layer in range(2):
        base=layer*per_layer
        for i in range(segs):
            a=base+i*2
            faces.append((a,a+2,a+3,a+1))
    for i in range(segs):
        a=i*2; b=a+per_layer
        faces.append((a,a+1,b+1,b))
        a=i*2+2; b=a+per_layer
        faces.append((a,b,b+1,a+1))
    faces.extend([(0,per_layer,per_layer+1,1),
                  (per_layer-2,per_layer-1,2*per_layer-1,2*per_layer-2)])
    mesh=bpy.data.meshes.new(name+" • watertight crescent ribbon")
    mesh.from_pydata(verts,[],faces); mesh.materials.append(material); mesh.update()
    ob=bpy.data.objects.new(name,mesh); bpy.context.collection.objects.link(ob)
    ob.location=location; ob.rotation_euler.x=math.radians(90)
    bevel=ob.modifiers.new("Soft polished crescent edge","BEVEL"); bevel.width=0.018; bevel.segments=3
    ob.modifiers.new("Crescent weighted normals","WEIGHTED_NORMAL")
    return ob
moon=add_crescent_solid("Golden crescent moon",0.40,0.34,0.19,0.10,gold_light,(0.05,0.65,3.78))

star_points = []
for i in range(10):
    a = math.pi / 2 + i * math.pi / 5
    r = 0.19 if i % 2 == 0 else 0.082
    star_points.append((r * math.cos(a), r * math.sin(a)))
star = extruded_polygon("Golden five-point star", star_points, 0.07, gold_light, (0.64, 0.65, 3.95))
star.rotation_euler.x = math.radians(90)

# Hand-finished 3D brass detailing around both lantern glass chambers:
# engraved collars, eight structural ribs, a crown and a small finial.
def decorate_lantern(cx, cy):
    for z, radius, minor in [(0.15, 0.125, 0.009), (0.34, 0.125, 0.009),
                             (0.18, 0.105, 0.004), (0.31, 0.105, 0.004)]:
        bpy.ops.mesh.primitive_torus_add(
            major_segments=48, minor_segments=10,
            major_radius=radius, minor_radius=minor,
            location=(cx, cy, z)
        )
        ring = bpy.context.object
        ring.name = "Lantern • turned brass collar"
        ring.data.materials.append(gold)
    for i in range(8):
        angle = 2 * math.pi * i / 8
        x = cx + 0.112 * math.cos(angle)
        y = cy + 0.112 * math.sin(angle)
        bpy.ops.mesh.primitive_cylinder_add(
            vertices=12, radius=0.0045, depth=0.155,
            location=(x, y, 0.245)
        )
        rib = bpy.context.object
        rib.name = "Lantern • brass glass guard rib"
        rib.data.materials.append(gold_light)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=24, ring_count=12, radius=0.025,
                                         location=(cx, cy, 0.365))
    crown = bpy.context.object
    crown.name = "Lantern • polished crown"
    crown.scale = (1.5, 1.5, 0.65)
    crown.data.materials.append(gold)
    bpy.ops.mesh.primitive_cone_add(vertices=24, radius1=0.018, radius2=0.002,
                                    depth=0.045, location=(cx, cy, 0.405))
    finial = bpy.context.object
    finial.name = "Lantern • pointed finial"
    finial.data.materials.append(gold_light)


# Ornate lantern enclosures: transparent glass, sculpted brass base, crown and scrollwork.
glass_mat=pbr_material("Lantern • translucent warm glass",(0.52,0.24,0.055),0.0,0.12,(0.22,0.075,0.012))
glass_bsdf=glass_mat.node_tree.nodes.get("Principled BSDF")
if glass_bsdf:
    if "Transmission Weight" in glass_bsdf.inputs: glass_bsdf.inputs["Transmission Weight"].default_value=0.58
    if "Alpha" in glass_bsdf.inputs: glass_bsdf.inputs["Alpha"].default_value=0.32
    if hasattr(glass_mat,"surface_render_method"): glass_mat.surface_render_method="DITHERED"
lantern_glow=pbr_material("Lantern • incandescent amber core",(1.0,0.28,0.025),0.0,0.2,(1.0,0.19,0.012))
def add_lantern_complete(cx,cy,side_label):
    # Turned brass foot and lower plinth.
    add_cylinder(side_label+" • broad brass foot",(cx,cy,0.065),0.18,0.09,gold,48,radius_top=0.15,bevel=0.008)
    add_cylinder(side_label+" • stepped base",(cx,cy,0.125),0.145,0.08,gold_light,48,radius_top=0.12,bevel=0.006)
    add_cylinder(side_label+" • lower collar",(cx,cy,0.16),0.125,0.035,gold,48)
    # Glass chamber, visible transparent cylinder with a glowing inner core.
    bpy.ops.mesh.primitive_cylinder_add(vertices=64,radius=0.105,depth=0.19,location=(cx,cy,0.25))
    pane=bpy.context.object; pane.name=side_label+" • clear glass chamber"; pane.data.materials.append(glass_mat)
    for p in pane.data.polygons:
        if len(p.vertices)==4: p.use_smooth=True
    # Crown and shoulder above the chamber.
    add_cylinder(side_label+" • upper shoulder",(cx,cy,0.355),0.135,0.055,gold,48,radius_top=0.105,bevel=0.006)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=32,ring_count=16,radius=0.10,location=(cx,cy,0.40))
    cap=bpy.context.object; cap.name=side_label+" • pierced lantern crown"; cap.scale=(1.0,1.0,0.50); cap.data.materials.append(gold)
    add_cylinder(side_label+" • crown collar",(cx,cy,0.435),0.07,0.045,gold_light,32,radius_top=0.045)
    add_cylinder(side_label+" • finial",(cx,cy,0.49),0.025,0.09,gold_light,24,radius_top=0.003)
    # Eight curved brass ribs frame the glass and meet the crown.
    for i in range(8):
        ang=math.tau*i/8
        px=cx+0.112*math.cos(ang); py=cy+0.112*math.sin(ang)
        make_branch(side_label+" • arched brass rib",
            [(px,py,0.16),(cx+0.145*math.cos(ang),cy+0.145*math.sin(ang),0.25),
             (cx+0.11*math.cos(ang),cy+0.11*math.sin(ang),0.35),(cx,cy,0.43)],
            [0.13,0.11,0.08,0.02],gold_light)
        # Repeated raised teardrop ornaments around the glass.
        bx=cx+0.116*math.cos(ang); by=cy+0.116*math.sin(ang)
        bpy.ops.mesh.primitive_uv_sphere_add(segments=16,ring_count=8,radius=0.025,location=(bx,by,0.255))
        ornament=bpy.context.object; ornament.name=side_label+" • brass glass rosette"
        ornament.scale=(0.65,0.65,1.8); ornament.data.materials.append(gold)
    # A tall curved carrying handle, an actual round-section metal tube.
    handle=make_branch(side_label+" • arched carrying handle",
        [(cx-0.105,cy,0.39),(cx-0.16,cy,0.56),(cx,cy,0.66),(cx+0.16,cy,0.56),(cx+0.105,cy,0.39)],
        [0.16,0.13,0.11,0.13,0.16],gold)
    return pane

add_lantern_complete(-1.52,-1.62,'Left lantern')
add_lantern_complete(1.52,-1.62,'Right lantern')
decorate_lantern(-1.52, -1.62)
decorate_lantern(1.52, -1.62)

# Real flame meshes and warm point lights inside the two glass lanterns.
def create_flame(name, x, y):
    # The source lantern glass occupies roughly z=0.16..0.34 after scaling.
    # Keep the whole flame inside that glass envelope instead of above the roof.
    levels = [(0.00, 0.035), (0.055, 0.032), (0.12, 0.022), (0.19, 0.010), (0.25, 0.0)]
    segments = 32
    verts, faces = [], []
    for z, radius in levels:
        for i in range(segments):
            a = 2 * math.pi * i / segments
            shift = 0.009 * (z / 0.15) ** 2
            verts.append((x + shift + radius * math.cos(a), y + radius * math.sin(a), z))
    for level in range(len(levels)-1):
        for i in range(segments):
            a = level * segments + i
            b = level * segments + (i + 1) % segments
            faces.append((a, b, b + segments, a + segments))
    mesh = bpy.data.meshes.new(name + " • flame volume")
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    obj.data.materials.append(flame_mat)
    obj.location.z = 0.18
    obj.scale = (1, 1, 1)
    for frame, sx, sy, sz in [(1, 1, 1, 1), (12, 0.94, 0.94, 1.06), (24, 1.04, 1.03, 0.96), (36, 0.96, 0.97, 1.04), (48, 1, 1, 1)]:
        obj.scale = (sx, sy, sz)
        obj.keyframe_insert(data_path="scale", frame=frame)
    light_data = bpy.data.lights.new(name + " • warm glow", "POINT")
    light_data.energy = 28
    light_data.color = (1.0, 0.32, 0.075)
    light_data.shadow_soft_size = 0.18
    light = bpy.data.objects.new(name + " • warm glow", light_data)
    bpy.context.collection.objects.link(light)
    light.location = (x, y, 0.255)
    for frame, energy in [(1, 28), (12, 34), (24, 23), (36, 31), (48, 28)]:
        light_data.energy = energy
        light_data.keyframe_insert(data_path="energy", frame=frame)
    return obj

create_flame("Left lantern • living flame", -1.52, -1.62)
create_flame("Right lantern • living flame", 1.52, -1.62)

# Hidden-at-night warm point lights at prayer-hall windows and minaret balconies.
# Filament toggles these by their stable node-name prefix at each prayer time.
prayer_light_positions = [
    (-0.72, -1.96, 0.42), (-0.36, -1.96, 0.58), (0.0, -1.96, 0.66),
    (0.36, -1.96, 0.58), (0.72, -1.96, 0.42),
    (-0.96, 0.08, 1.52), (0.96, 0.08, 1.52),
]
for index, position in enumerate(prayer_light_positions):
    light_data = bpy.data.lights.new("Prayer warm window light %02d" % index, "POINT")
    light_data.energy = 1.0
    light_data.color = (1.0, 0.58, 0.28)
    light_data.shadow_soft_size = 0.20
    light_obj = bpy.data.objects.new("PRAYER_WINDOW_LIGHT_%02d" % index, light_data)
    bpy.context.collection.objects.link(light_obj)
    light_obj.location = position


# Soft deep-blue night sky and distant cloud banks, kept behind the architecture.
cloud_rng=random.Random(20261128)
cloud_mat=pbr_material("Night sky • silver blue cloud",(0.055,0.09,0.16),0.0,0.94)
for idx in range(8):
    side=-1 if idx<4 else 1
    x=side*cloud_rng.uniform(3.2,4.5)
    z=cloud_rng.uniform(1.6,2.8)
    y=cloud_rng.uniform(1.6,2.4)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=24,ring_count=12,radius=0.55,location=(x,y,z))
    cloud=bpy.context.object
    cloud.name="Distant night cloud • soft bank"
    cloud.scale=(1.5,0.35,0.45)
    cloud.data.materials.append(cloud_mat)
    for p in cloud.data.polygons: p.use_smooth=True

# Fill the previously empty horizon with a complete, restrained 3D night garden.
# All scenery stays close to the hero bounds so Filament auto-framing remains stable.
distant_earth = pbr_material("Horizon • deep indigo hills", (0.012, 0.028, 0.075), 0.0, 0.98)
distant_city = pbr_material("Horizon • distant old city", (0.018, 0.052, 0.105), 0.0, 0.88)
city_gold = pbr_material("Horizon • tiny warm windows", (0.95, 0.48, 0.12), 0.0, 0.45, (0.32, 0.10, 0.018))
# Two overlapping sculpted mountain ridges create depth behind the mosque.
for ridge_index, (y, base_z, peak) in enumerate([(3.05, 0.15, 1.05), (2.72, 0.12, 0.72)]):
    verts=[]
    count=34
    for i in range(count+1):
        x=-4.35 + 8.7*i/count
        wave=(0.5+0.5*math.sin(i*0.83+ridge_index*1.7))
        z=base_z+peak*(0.25+0.75*wave)
        verts.extend([(x,y,z),(x,y,0.0)])
    faces=[]
    for i in range(count):
        k=i*2
        faces.append((k,k+2,k+3,k+1))
    mesh=bpy.data.meshes.new("Distant mountain ridge mesh")
    mesh.from_pydata(verts,[],faces); mesh.materials.append(distant_earth if ridge_index==0 else distant_city)
    obj=bpy.data.objects.new("Night horizon • layered mountain ridge %02d"%ridge_index,mesh)
    bpy.context.collection.objects.link(obj)
# A low old-city silhouette: domed roofs, towers and warm pinprick windows.
for i in range(19):
    x=-4.05+i*0.45
    height=0.28+0.42*(0.5+0.5*math.sin(i*1.91))
    y=2.48+0.04*math.sin(i)
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x,y,height/2))
    block=bpy.context.object; block.name="Distant Ramadan town • stone house %02d"%i
    block.dimensions=(0.34,0.28,height); block.data.materials.append(distant_city)
    bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    if i%3==0:
        bpy.ops.mesh.primitive_uv_sphere_add(segments=12,ring_count=8,radius=0.12,location=(x,y,height+0.045))
        dome=bpy.context.object; dome.name="Distant town • little dome"; dome.scale=(1.25,1.0,0.62); dome.data.materials.append(distant_city)
    for wz in (0.22,0.38):
        if wz < height-0.03:
            bpy.ops.mesh.primitive_cube_add(size=1, location=(x,y-0.145,wz))
            win=bpy.context.object; win.name="Distant town • golden window"
            win.dimensions=(0.045,0.018,0.065); win.data.materials.append(city_gold)
            bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
# Dense low flower beds frame the courtyard edges without hiding the kitten or lanterns.
flower_white=pbr_material("Garden • ivory jasmine petals",(0.92,0.83,0.62),0.0,0.52,(0.22,0.16,0.08))
flower_gold=pbr_material("Garden • amber flower centers",(0.95,0.52,0.10),0.0,0.42,(0.24,0.08,0.01))
leaf_green=pbr_material("Garden • glossy emerald leaves",(0.018,0.16,0.065),0.0,0.68)
garden_rng=random.Random(20261129)
for side in (-1,1):
    for i in range(42):
        x=side*garden_rng.uniform(2.15,4.0)
        y=garden_rng.uniform(-2.55,0.95)
        z=0.035
        bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=1,radius=garden_rng.uniform(0.045,0.085),location=(x,y,z+0.06))
        leaf=bpy.context.object; leaf.name="Courtyard garden • low flowering shrub"
        leaf.scale=(1.45,0.72,0.72); leaf.data.materials.append(leaf_green)
        if i%2==0:
            bpy.ops.mesh.primitive_uv_sphere_add(segments=12,ring_count=8,radius=0.052,location=(x,y,z+0.13))
            petal=bpy.context.object; petal.name="Courtyard garden • jasmine blossom"
            petal.scale=(1.0,0.72,0.55); petal.data.materials.append(flower_white if i%4 else flower_gold)
# A few distant cypress silhouettes add vertical rhythm at the far edges.
for x in (-3.85,-3.35,3.38,3.88):
    bpy.ops.mesh.primitive_cone_add(vertices=20,radius1=0.24,radius2=0.018,depth=1.25,location=(x,2.12,0.64))
    cypress=bpy.context.object; cypress.name="Horizon garden • slender cypress"
    cypress.data.materials.append(leaf_green)

# A field of tiny emissive 3D stars behind the architecture.
star_mat = pbr_material("Ramadan • cool starlight", (0.48, 0.72, 0.88), 0.0, 0.3, (0.18, 0.34, 0.52))
star_rng = random.Random(20261127)
for index in range(140):
    radius = star_rng.uniform(0.006, 0.016)
    x = star_rng.uniform(-2.25, 2.25)
    y = star_rng.uniform(1.8, 3.8)
    z = star_rng.uniform(3.25, 5.1)
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=1, radius=radius, location=(x, y, z))
    star_obj = bpy.context.object
    star_obj.name = "Distant 3D star %02d" % index
    star_obj.data.materials.append(star_mat)

# A subtle breathing motion for the sleeping kitten.
for frame, factor in [(1, 1.0), (30, 1.018), (60, 1.0)]:
    cat_root.scale = (1.0 * factor, 1.0, 1.0 * factor)
    cat_root.keyframe_insert(data_path="scale", frame=frame)

# Keep the scene in a gentle looping animation range.
scene = bpy.context.scene
scene.frame_start = 1
scene.frame_end = 60
scene.render.fps = 30
scene.world.color = (0.002, 0.004, 0.012)
scene.world.use_nodes = True
world_bg = scene.world.node_tree.nodes.get("Background")
world_bg.inputs["Color"].default_value = (0.008, 0.022, 0.075, 1.0)
world_bg.inputs["Strength"].default_value = 0.42
scene.view_settings.view_transform = "AgX"
scene.view_settings.look = "AgX - Medium High Contrast"
scene.view_settings.exposure = 0.45
scene.view_settings.gamma = 1.0
scene.render.resolution_x = 1920
scene.render.resolution_y = 1080
scene.render.resolution_percentage = 100

# Render a real 3D proof image in CI to catch framing and material defects before APK delivery.
scene = bpy.context.scene
available_engines = {item.identifier for item in scene.render.bl_rna.properties["engine"].enum_items}
if "BLENDER_EEVEE_NEXT" in available_engines:
    scene.render.engine = "BLENDER_EEVEE_NEXT"
elif "BLENDER_EEVEE" in available_engines:
    scene.render.engine = "BLENDER_EEVEE"
camera_data = bpy.data.cameras.new("Ramadan hero preview camera")
camera = bpy.data.objects.new("Ramadan hero preview camera", camera_data)
scene.collection.objects.link(camera)
camera.location = (0.65, -12.7, 5.25)
target = Vector((0.0, -0.10, 1.78))
camera.rotation_euler = (target - camera.location).to_track_quat("-Z", "Y").to_euler()
camera_data.lens = 43
scene.camera = camera
key_data = bpy.data.lights.new("Preview softbox key", "AREA")
key_data.energy = 2400
key_data.shape = "DISK"
key_data.size = 7.0
key_obj = bpy.data.objects.new("Preview softbox key", key_data)
scene.collection.objects.link(key_obj)
key_obj.location = (-5.0, -3.0, 8.5)
# Warm frontal fill lifts the mosque facade, kitten and brass lanterns out of shadow.
fill_data = bpy.data.lights.new("Warm courtyard fill", "AREA")
fill_data.energy = 1400
fill_data.color = (1.0, 0.72, 0.46)
fill_data.shape = "DISK"
fill_data.size = 5.0
fill_obj = bpy.data.objects.new("Warm courtyard fill", fill_data)
scene.collection.objects.link(fill_obj)
fill_obj.location = (0.0, -6.0, 3.6)
fill_obj.rotation_euler = (Vector((0.0, 0.0, 1.2)) - fill_obj.location).to_track_quat("-Z", "Y").to_euler()
key_obj.rotation_euler = (Vector((0.0, 0.0, 1.0)) - key_obj.location).to_track_quat("-Z", "Y").to_euler()
scene.render.resolution_x = 1920
scene.render.resolution_y = 1080
scene.render.resolution_percentage = 90
scene.render.image_settings.file_format = "PNG"
scene.render.filepath = os.path.join(ROOT, "ramadan-3d-preview.png")
moon_data = bpy.data.lights.new("Moonlight • cool cinematic rim", "AREA")
moon_data.energy = 1250
moon_data.color = (0.28, 0.48, 0.82)
moon_data.shape = "DISK"
moon_data.size = 8.0
moon_obj = bpy.data.objects.new("Moonlight • cool cinematic rim", moon_data)
scene.collection.objects.link(moon_obj)
moon_obj.location = (4.5, 3.0, 7.5)
moon_obj.rotation_euler = (Vector((0.0, 0.0, 1.0)) - moon_obj.location).to_track_quat("-Z", "Y").to_euler()
# The dark navy world and layered cloud meshes provide the night atmosphere.
# Avoid a giant volumetric cube: it made the preview foggy and unnecessarily expensive.
if hasattr(scene, "eevee") and hasattr(scene.eevee, "taa_render_samples"):
    scene.eevee.taa_render_samples = 32
bpy.ops.render.render(write_still=True)
print("Rendered 3D scene preview:", scene.render.filepath)

# Save the complete editable native Blender project before exporting the runtime GLB.
bpy.ops.object.select_all(action="SELECT")
bpy.context.view_layer.objects.active = mosque_root
bpy.ops.wm.save_as_mainfile(filepath=BLEND_OUT)
print("Saved editable Blender project:", BLEND_OUT, os.path.getsize(BLEND_OUT), "bytes")

# Select every scene object for a complete self-contained GLB export.
bpy.ops.object.select_all(action="SELECT")
bpy.context.view_layer.objects.active = mosque_root
bpy.ops.export_scene.gltf(
    filepath=OUT,
    export_format="GLB",
    export_animations=True,
    export_skins=True,
    export_materials="EXPORT",
    export_image_format="AUTO",
    export_apply=True,
    export_cameras=False,
    export_lights=True,
)
print("Created Ramadan 3D scene:", OUT, os.path.getsize(OUT), "bytes")
