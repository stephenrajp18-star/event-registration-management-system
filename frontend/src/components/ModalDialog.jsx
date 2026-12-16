import { useEffect, useId, useRef } from 'react';

export function ModalDialog({ open, title, onClose, children, maxWidth = '640px' }) {
  const dialogRef = useRef(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open && !dialog.open) {
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  // Fallback light-dismiss for browsers without native closedby="any"
  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || 'closedBy' in HTMLDialogElement.prototype) return;

    let pressedOutside = false;
    const isOutside = (e) => {
      const r = dialog.getBoundingClientRect();
      return (
        e.clientX < r.left ||
        e.clientX > r.right ||
        e.clientY < r.top ||
        e.clientY > r.bottom
      );
    };

    const handleDown = (e) => {
      pressedOutside = isOutside(e);
    };
    const handleUp = (e) => {
      if (pressedOutside && isOutside(e)) {
        dialog.close();
      }
      pressedOutside = false;
    };

    dialog.addEventListener('pointerdown', handleDown);
    dialog.addEventListener('pointerup', handleUp);
    return () => {
      dialog.removeEventListener('pointerdown', handleDown);
      dialog.removeEventListener('pointerup', handleUp);
    };
  }, []);

  return (
    <dialog
      ref={dialogRef}
      className="modal-dialog"
      style={{ '--dialog-max-width': maxWidth }}
      closedby="any"
      aria-labelledby={titleId}
      onClose={onClose}
    >
      <div className="modal-dialog__surface">
        <header className="modal-dialog__header">
          <h1 id={titleId} className="modal-dialog__title">
            {title}
          </h1>
          <button
            type="button"
            className="modal-dialog__close"
            aria-label="Close dialog"
            onClick={() => dialogRef.current?.close()}
          >
            ×
          </button>
        </header>
        <div className="modal-dialog__body">{children}</div>
      </div>
    </dialog>
  );
}
