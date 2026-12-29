#!/bin/bash

if latest_tag=$(git describe --tags --abbrev=0 2>/dev/null); then
    git log "$latest_tag..HEAD" --oneline --abbrev-commit
else
    git log HEAD --oneline --abbrev-commit
fi
