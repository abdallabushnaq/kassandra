# Files of the presentation of December 2026

`docs/index.html` uses the files in this folder. It needs no server and no internet connection.

- `chart.js` is the chart code of the server. To update it, run `build-chart.sh`.
- `data.js` holds the chart data and Quality Board numbers of the sprints Rome and London, exported from the demo
  database, the three simulations of Rome, and the overview of all sprints.
- `media` holds clips from the introduction videos 13 and 14, and screenshots.
- `fonts` holds the font Archivo, which has its own license.

## Every presentation keeps its own files

A presentation shows Kassandra as it was at that time. So its pictures must not change when the pages change.

- The files are in a folder with the date: `docs/presentation-<year>-<month>`.
- Never link to pictures of the wiki or of the help. Copy them into the folder.
- `docs/index.html` is the newest presentation. Before a new one replaces it, rename the old one to
  `presentation-<year>-<month>.html` and add a link to it in the README of the project.
