#!/bin/sh
# Lets the pods reach the servers from compose.yaml by name: mysql, mongo, kafka, redis and mailpit.
# kind puts its cluster into a Docker network called "kind". This script adds the five containers to it.
for name in mysql mongo kafka redis mailpit; do
  docker network connect --alias "$name" kind "cattree-$name" && echo "$name is in the cluster's network"
done
