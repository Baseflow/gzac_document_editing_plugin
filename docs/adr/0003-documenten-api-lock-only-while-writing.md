# The Documenten API lock is held only while writing

The Documenten API lock has no expiry: an abandoned lock stays until someone with the `documenten.geforceerd-unlock` scope releases it. So we hold the lock only for the seconds of each write (lock, check that no **Outside Change** happened since the **Base Version**, write the new **Version**, unlock), not for the whole **Editing Session**. An **Outside Change** makes the editor show its standard conflict dialog. When nobody is left to see that dialog, for example on the final save or an abandoned session, the edits become a **Recovery Document**, so nothing is lost or silently overwritten.

## Considered Options

- **Hold the lock for the whole Editing Session**: other systems couldn't change the **Document** while it is open. Rejected because a crash or an abandoned session would leave the **Document** locked indefinitely.

## Consequences

- An **Editing Session** counts as abandoned when the last WOPI access token (10 hours) expires without a final save. Its latest in-between save then becomes a **Version**, or a **Recovery Document** if an **Outside Change** happened.
- If our app stops in the middle of a write, the lock is released by a cleanup job that needs the `documenten.geforceerd-unlock` scope.
