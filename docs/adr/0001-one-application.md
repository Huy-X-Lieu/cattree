# 0001: CatTree is one application, not several services.

Status: accepted, December 2026

## Context
CatTree is a small-scale app. Splitting it into microservices would mean separate Spring Boot applications and network connections, which would create more problems than benefits.

## Decision
We will build CatTree as one monolithic application, organized into packages.

## Alternative 
- Microservices reduce startup time, let each component scale separately, and allow us to update one component without shutting down the whole app.
- However, it is better for us to stick with the monolithic architecture for now until
  part of the app needs to scale. Then, we can split off only the services that are needed.

## Consequence
- We have to shut down the application whenever we need to update something.
- A failing component will take down the entire application.