# NexCut Studio architecture

## Product direction

NexCut is one Android application and one project workspace, not a collection of separately installed apps. Its tools are distinct editing workspaces that can open the same project or exchange editable assets without leaving NexCut.

## Workspaces

1. **NexCut Editor** — the existing multitrack video and motion-graphics editor. This remains the primary timeline and final export workspace.
2. **NexCut Rig** — 2D skeletal animation: bones, inverse kinematics, meshes/deformation, reusable actors, poses and performances. The Android implementation is already embedded in this repository through the `third_party/KinetiFrame` submodule and the `:kinetiframeHost` module. The in-app entry point is the compact `Rig` chip in the home bar.
3. **NexCut Draw** — drawing, layers, frame-by-frame animation and reusable artwork. Reuse existing drawing and layer capabilities before adding another rendering engine.
4. **NexCut Motion** — keyframe animation, typography, shapes, masks, camera movement and motion effects. Reuse the current NexCut engine and timeline.
5. **NexCut Audio** — voice recording, multitrack audio editing, waveform, mixing and sound effects. Reuse existing audio processing and export infrastructure where possible.

## Shared project and asset exchange

All workspaces must use one project identity and a shared asset registry. A handoff should pass an editable object whenever the receiving workspace supports its format; it must not flatten everything to a bitmap or video by default.

The shared handoff record should carry:

- stable asset ID and asset kind;
- source project ID and source workspace;
- native format and format version;
- project-relative payload and optional preview paths;
- timing information (frame rate, start time, duration and trim range) where applicable;
- references to dependent assets such as images, fonts, audio and actor rigs.

Examples:

- Draw → Rig: layered character artwork with layer names and pivots.
- Rig → Editor: actor rig and performance data, retaining bones and animation keys.
- Motion → Editor: editable title/shape/effect composition and keyframes.
- Audio → Editor: editable audio clip, trims, gain and effect chain.
- Editor → another workspace: selected clip, frame or source asset, with its source reference retained.

If native interchange is unavailable, offer an explicit rendered fallback (PNG sequence, video or audio) and clearly label it as flattened.

## Navigation

The home screen is the workspace launcher. Each workspace opens inside the same NexCut APK and shares the same project library. Switching workspaces must preserve the current project and return path. Avoid launching external editor apps or asking the user to export/import manually for ordinary handoffs.

## Branding and external links

- User-facing product names are NexCut Editor, NexCut Rig, NexCut Draw, NexCut Motion and NexCut Audio.
- Do not expose upstream product names, GitHub/Discord/community invitations, contributor links, external support portals or community browsing in normal app screens.
- Keep technical endpoints hidden from normal UI when required for updates or model downloads.
- Preserve mandatory open-source license texts, copyright notices and third-party attributions in the legal notices. Do not remove or rewrite those notices to conceal upstream authorship.

## Implementation order

1. Audit every visible entry point and every external-link action; remove community/social navigation and replace generic error/update wording without breaking internal downloads or updates.
2. Finish the NexCut-branded workspace launcher and route existing Editor and Rig workspaces through it.
3. Define and test the shared asset/handoff contract before adding more editors.
4. Expose existing Draw, Motion and Audio capabilities as focused workspaces, reusing current engines rather than duplicating them.
5. Add native Rig-to-Editor and Audio-to-Editor handoff, then expand the remaining directions.
6. Run unit tests, Android lint and the full signed APK workflow after each integration stage.

## Constraints

- Keep the current Editor stable while adding workspaces incrementally.
- Do not embed entire desktop applications just to obtain a feature; integrate only suitable engines/modules after checking Android compatibility, dependency size and license obligations.
- Do not call a workspace complete until its editing, saving, reopening, handoff and export paths work on Android.
