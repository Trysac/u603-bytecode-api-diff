# Compare an API model read with ASM and keep only API members

Status: accepted (generated, pending human review)

## Context

Binary compatibility depends on the class file shape (access flags, descriptors, supertypes), not on source. The tool must run on JARs without loading classes, must resist hostile archives and must treat members moved to a superclass as compatible.

## Decision

ApiReader reads class files with ASM (code skipped) into an immutable Api model holding only public and protected, non-synthetic classes, methods and fields, with size limits and a typed error. ApiDiff compares two models by member key (name plus descriptor), reports a changed descriptor as removal plus addition, and looks up removed members in the supertypes of the new class that are in the new JAR.

## Consequences

Classes are never loaded, so reading is safe and fast. Members that leave the API by becoming package-private or private are reported as removed. Supertypes that are not public or protected are not in the model, so members moved into them look removed. Source compatibility, behaviour and generics-only changes are not detected.
