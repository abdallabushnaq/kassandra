#!/bin/sh
# Builds chart.js from the chart code of the server. Needs node and the node_modules of the project.
cd "$(dirname "$0")/../.." || exit 1
printf "import './src/main/frontend/js/burndown/gantt-burndown-bundle.ts';\nimport './src/main/frontend/js/sprints-overview/sprints-overview-bundle.ts';\n" |
    npx esbuild --bundle --format=iife --minify --target=es2020 --log-level=warning \
        --loader=ts --outfile=docs/presentation/chart.js || exit 1
# The menu opens pages of the server, so the presentation does not have it.
sed -i 's/; Right mouse button: menu//' docs/presentation/chart.js
