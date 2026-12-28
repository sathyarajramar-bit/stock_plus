import { AbstractControl, FormGroup, ValidationErrors, ValidatorFn } from '@angular/forms';
import { ApiException } from '../../core/api/api.models';

const PASSWORD_MIN_LENGTH = 8;
const PASSWORD_MAX_BYTES = 72;

/** The same password policy the server enforces, checked early for quicker feedback. */
export const passwordPolicy: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value: string = control.value ?? '';
  if (value === '') {
    return null; // "required" reports an empty field
  }
  const valid =
    value.length >= PASSWORD_MIN_LENGTH &&
    new TextEncoder().encode(value).length <= PASSWORD_MAX_BYTES &&
    /\p{L}/u.test(value) &&
    /\p{Nd}/u.test(value);
  return valid ? null : { passwordPolicy: true };
};

/**
 * Shows the server's per-field validation messages on the matching form fields.
 * Returns false when the error has none, so the caller shows the general message instead.
 */
export function applyServerErrors(form: FormGroup, error: ApiException): boolean {
  let applied = false;
  for (const detail of error.details) {
    const control = form.get(detail.field);
    if (control) {
      control.setErrors({ ...control.errors, server: detail.message });
      control.markAsTouched();
      applied = true;
    }
  }
  return applied;
}

/** The message for the first problem of a field, or an empty string when it is valid. */
export function fieldError(control: AbstractControl | null, label: string): string {
  const errors = control?.errors;
  if (!errors) {
    return '';
  }
  if (errors['required']) {
    return `${label} is required`;
  }
  if (errors['email']) {
    return 'Enter a valid email address';
  }
  if (errors['maxlength']) {
    return `${label} can have at most ${errors['maxlength'].requiredLength} characters`;
  }
  if (errors['passwordPolicy']) {
    return 'Use 8 to 72 characters with at least one letter and one digit';
  }
  if (errors['server']) {
    return `${label} ${errors['server']}`;
  }
  return `${label} is not valid`;
}
