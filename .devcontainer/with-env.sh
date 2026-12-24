#!/usr/bin/env bash
# Runs a command with the variables from a Docker env file:
#   .devcontainer/with-env.sh backend/.env.vdypBackend <command> [args...]
# Values are taken literally, because Docker env files are not shell scripts.
set -euo pipefail

if [ "$#" -lt 2 ]; then
	echo "Usage: $0 <env-file> <command> [args...]" >&2
	exit 2
fi

env_file=$1
shift

while IFS= read -r line || [ -n "$line" ]; do
	line=${line%$'\r'}
	[[ $line =~ ^[[:space:]]*([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]] || continue
	name=${BASH_REMATCH[1]}
	value=${BASH_REMATCH[2]}
	if [[ $value =~ ^\"(.*)\"[[:space:]]*$ || $value =~ ^\'(.*)\'[[:space:]]*$ ]]; then
		value=${BASH_REMATCH[1]}
	fi
	export "$name=$value"
done < "$env_file"

exec "$@"
