{{/*
Expand the name of the chart.
*/}}
{{- define "backend.name" -}}
{{- printf "backend" }}
{{- end }}

{{/*
Create a default fully qualified app name.
We truncate at 63 chars because some Kubernetes name fields are limited to this (by the DNS naming spec).
If release name contains chart name it will be used as a full name.
*/}}
{{- define "backend.fullname" -}}
{{- $componentName := include "backend.name" .  }}
{{- if .Values.backend.fullnameOverride }}
{{- .Values.backend.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $componentName | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}

{{/*
Common labels
*/}}
{{- define "backend.labels" -}}
{{ include "backend.selectorLabels" . }}
{{- if .Values.global.tag }}
app.kubernetes.io/image-version: {{ .Values.global.tag | quote }}
{{- end }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/short-name: {{ include "backend.name" . }}
{{- end }}

{{/*
Selector labels
*/}}
{{- define "backend.selectorLabels" -}}
app.kubernetes.io/name: {{ include "backend.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end }}

{{/*
Convert a duration in whole seconds ("240s" or 240) to an integer. Other formats fail the render.
*/}}
{{- define "backend.durationSeconds" -}}
{{- $duration := .value | toString }}
{{- if not (regexMatch "^[0-9]+s?$" $duration) }}
{{- fail (printf "%s must be a whole number of seconds such as 240s, but is %q" .name $duration) }}
{{- end }}
{{- trimSuffix "s" $duration | int }}
{{- end }}

{{/*
Termination grace period in seconds. Fails the render unless it exceeds the shutdown delay plus the shutdown timeout,
because a shorter period lets Kubernetes kill the pod while requests are still in flight.
*/}}
{{- define "backend.terminationGracePeriodSeconds" -}}
{{- $gracePeriod := .Values.backend.terminationGracePeriodSeconds | default 260 | int }}
{{- $delay := include "backend.durationSeconds" (dict "name" "backend.env.VDYP_SHUTDOWN_DELAY" "value" (.Values.backend.env.VDYP_SHUTDOWN_DELAY | default "10s")) | int }}
{{- $timeout := include "backend.durationSeconds" (dict "name" "backend.env.VDYP_SHUTDOWN_TIMEOUT" "value" (.Values.backend.env.VDYP_SHUTDOWN_TIMEOUT | default "240s")) | int }}
{{- if le $gracePeriod (add $delay $timeout | int) }}
{{- fail (printf "backend.terminationGracePeriodSeconds (%d) must exceed VDYP_SHUTDOWN_DELAY (%ds) plus VDYP_SHUTDOWN_TIMEOUT (%ds)" $gracePeriod $delay $timeout) }}
{{- end }}
{{- $gracePeriod }}
{{- end }}
