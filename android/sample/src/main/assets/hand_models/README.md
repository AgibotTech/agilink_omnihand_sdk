# Android hand preview models

These four GLB assets contain only the visual meshes and articulated link tree
for OmniHand 2025 and OmniHand 3 Lite S, including left and right hands.
They are display models, not collision or manufacturing geometry.

The total uncompressed GLB size is under 5 MiB. Mesh vertices are welded and
reduced using quadric error to a target of 5,000 triangles per distinct mesh.
Feature-rich meshes may retain more faces, up to a hard limit of 20,000, rather
than forcing additional distortion. Repeated links share mesh data.
Corner-angle weighted normals smooth curved
surfaces without favoring large triangles. Edges above 65 degrees keep separate
normals to retain mechanical creases. No textures, collision meshes,
inertial data or desktop rendering libraries are included.

Each GLB records the source description repository commit and URDF SHA-256 in
its top-level `extras`. Joint `extras` bind the active angle array to the URDF
axis; passive joints use URDF mimic coefficients, with the same O10 nonlinear
coupling used by Toolbox. Preview poses are mapped targets, not measured device
feedback. The assets work offline.

Maintainers can regenerate them from the two product description checkouts:

```sh
python -m pip install -r scripts/requirements-hand-models.txt
python scripts/generate_android_hand_models.py --descriptions /path/to/descriptions
python -m unittest discover -s scripts/tests -p test_generate_android_hand_models.py
```

`descriptions/` must contain `omnihand_2025_description/` and `h3l_s_description/`.
The two repositories are hosted under `agilink/urdf` on the company Git service.
Normal SDK/Sample builds consume these checked-in GLBs and need neither the
original description repositories nor mesh conversion tools. The NumPy and
fast-simplification packages are used only for offline asset regeneration and
are not dependencies of the SDK, Vision AAR or Sample application.
