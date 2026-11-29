# 0008. Start with what you name, not the image you left on

Accepted, 2026-11-29.

## Context

WIN-08 (Pauta 6.2.0, a SHOULD) asks that the main window's size, place and maximized state come
back at the next launch and, in an app that opens documents, "the items that were open". Mirada
already put the window back. The question was whether a launch with no file named should also
reopen the image last shown, with its folder behind it.

Mirada is a viewer: nearly every launch is a double-click on a file, or `mirada photo.jpg`, which
names what to open. A launch with nothing named is the user reaching for Open, Open Folder or Open
Recent, and the empty window offers those three at once. Reopening the last image would put a photo
on screen that the user did not ask for, which may be private, at every bare launch.

## Decision

- A launch with no file opens the empty window, as before. Nothing of the last session's images is
  reopened. `--no-session` (CLI-04) is still accepted and changes nothing.
- What WIN-08 and its neighbours keep is kept, in `session.properties` beside the settings (SET-08):
  the window's place and maximized state, which panels were open (TABS-15), the recent folders that
  Open Recent offers, and the zoom of the last image left zoomed in, which comes back when that
  image is opened again (WIN-09).
- WIN-08 is a deviation in `pauta.json`, pointing here.

## Consequences

- No image is ever shown unasked, at the cost of one click (Open Recent, or the empty window's own
  button) to get back to where you were.
- The session file holds a path to the last image left zoomed in and the recent folders; it is not
  exported with Export Configuration, as it describes this computer.
- If users ask for it, a setting ("Reopen the last image at start", off by default) would end the
  deviation without changing what a bare launch does for anyone else.
