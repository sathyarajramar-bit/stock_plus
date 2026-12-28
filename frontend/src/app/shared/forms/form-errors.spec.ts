import { FormControl, FormGroup, Validators } from '@angular/forms';
import { describe, expect, it } from 'vitest';
import { ApiException } from '../../core/api/api.models';
import { applyServerErrors, fieldError, passwordPolicy } from './form-errors';

describe('passwordPolicy', () => {
  const check = (value: string) => passwordPolicy(new FormControl(value));

  it.each(['abcdefg1', 'Tr4ding-desk', 'पासवर्ड12345'])('accepts %s', (password) => {
    expect(check(password)).toBeNull();
  });

  it.each(['abc1', 'abcdefgh', '12345678', 'a1' + 'x'.repeat(71)])('rejects %s', (password) => {
    expect(check(password)).toEqual({ passwordPolicy: true });
  });

  it('leaves an empty value to the required rule', () => {
    expect(check('')).toBeNull();
  });
});

describe('applyServerErrors', () => {
  const newForm = () =>
    new FormGroup({
      email: new FormControl('taken@example.com', { nonNullable: true, validators: [Validators.required] }),
      password: new FormControl('abcdefg1', { nonNullable: true }),
    });

  it('puts each server message on its field', () => {
    const form = newForm();
    const error = new ApiException(400, 'VALIDATION_FAILED', 'Request validation failed', [
      { field: 'email', message: 'must be a well-formed email address' },
    ]);

    expect(applyServerErrors(form, error)).toBe(true);
    expect(fieldError(form.controls.email, 'Email')).toBe('Email must be a well-formed email address');
    expect(form.controls.email.touched).toBe(true);
    expect(form.controls.password.valid).toBe(true);
  });

  it('clears the server message as soon as the user edits the field', () => {
    const form = newForm();
    applyServerErrors(form, new ApiException(400, 'VALIDATION_FAILED', 'x', [{ field: 'email', message: 'is taken' }]));

    form.controls.email.setValue('other@example.com');

    expect(form.controls.email.valid).toBe(true);
  });

  it('reports that nothing was applied when the error names no known field', () => {
    const form = newForm();

    expect(applyServerErrors(form, new ApiException(409, 'CONFLICT', 'Already exists'))).toBe(false);
    expect(
      applyServerErrors(form, new ApiException(400, 'VALIDATION_FAILED', 'x', [{ field: 'other', message: 'bad' }])),
    ).toBe(false);
  });
});

describe('fieldError', () => {
  it('describes the first problem in words', () => {
    const control = new FormControl('', [Validators.required, Validators.email]);
    expect(fieldError(control, 'Email')).toBe('Email is required');

    control.setValue('not-an-email');
    expect(fieldError(control, 'Email')).toBe('Enter a valid email address');

    control.setValue('asha@example.com');
    expect(fieldError(control, 'Email')).toBe('');
  });
});
