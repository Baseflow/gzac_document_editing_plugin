# Document Editing

Lets a **Case Worker** edit an existing **Document** of a **Case** in the browser and save the result as a new **Version** of that same **Document**.

## Language

**Case**:
A unit of municipal work handled in GZAC, to which **Documents** are attached.
_Avoid_: Zaak, dossier, file

**Case Worker**:
A GZAC user who handles a **Case** and edits its **Documents**.
_Avoid_: Behandelaar, employee, user

**Document**:
A single file attached to a **Case** and stored in the Documenten API, identified independently of its **Versions**.
_Avoid_: Informatieobject, attachment, file

**Editable Document**:
A **Document** in an office format: modern Office (DOCX, XLSX, PPTX), legacy Office (DOC, XLS, PPT) or ODF (ODT, ODS, ODP). Only these can be edited.
_Avoid_: Office file, supported file

**Editing Session**:
The single shared period during which one or more **Case Workers** have the same **Document** open in the editor, each either viewing or editing it; a **Document** has at most one at a time.
_Avoid_: Edit lock, checkout

**Version**:
One saved state of a **Document**; editing a **Document** produces a new **Version** and leaves earlier ones intact.
_Avoid_: Revision, copy

**Base Version**:
The **Version** of a **Document** that an **Editing Session** started from, or last saved.
_Avoid_: Original, checked-out version

**Outside Change**:
A **Version** of a **Document** created by anything other than its current **Editing Session**, after that session's **Base Version**. Metadata changes are not **Outside Changes**.
_Avoid_: Conflict, concurrent edit

**Recovery Document**:
A new **Document** on the same **Case**, holding the unsaved edits of an **Editing Session** that ended after an **Outside Change**, and marked by its name as a recovery copy.
_Avoid_: Temp document, backup, copy
