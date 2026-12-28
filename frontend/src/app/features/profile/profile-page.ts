import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { toApiException } from '../../core/api/api-error.interceptor';
import { AuthService } from '../../core/auth/auth.service';
import { applyServerErrors, fieldError, passwordPolicy } from '../../shared/forms/form-errors';
import { ProfileApi } from './profile.api';

@Component({
  selector: 'sp-profile-page',
  imports: [DatePipe, ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule],
  templateUrl: './profile-page.html',
  styleUrl: './profile-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProfilePage {
  private readonly auth = inject(AuthService);
  private readonly profileApi = inject(ProfileApi);
  private readonly router = inject(Router);
  private readonly snackBar = inject(MatSnackBar);
  private readonly formBuilder = inject(FormBuilder).nonNullable;

  protected readonly user = this.auth.user;
  protected readonly fieldError = fieldError;

  protected readonly profileForm = this.formBuilder.group({
    fullName: [this.user()?.fullName ?? '', [Validators.required, Validators.maxLength(100)]],
  });
  protected readonly savingProfile = signal(false);
  protected readonly profileError = signal('');

  protected readonly passwordForm = this.formBuilder.group({
    currentPassword: ['', [Validators.required]],
    newPassword: ['', [Validators.required, passwordPolicy]],
  });
  protected readonly savingPassword = signal(false);
  protected readonly passwordError = signal('');

  protected saveProfile(): void {
    if (this.profileForm.invalid) {
      this.profileForm.markAllAsTouched();
      return;
    }
    this.savingProfile.set(true);
    this.profileError.set('');
    this.profileApi.updateProfile(this.profileForm.controls.fullName.value).subscribe({
      next: (user) => {
        this.auth.setUser(user);
        this.profileForm.reset({ fullName: user.fullName });
        this.savingProfile.set(false);
        this.snackBar.open('Profile saved', undefined, { duration: 3000 });
      },
      error: (error: unknown) => {
        this.savingProfile.set(false);
        const apiError = toApiException(error);
        if (!applyServerErrors(this.profileForm, apiError)) {
          this.profileError.set(apiError.message);
        }
      },
    });
  }

  protected changePassword(): void {
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    const { currentPassword, newPassword } = this.passwordForm.getRawValue();
    this.savingPassword.set(true);
    this.passwordError.set('');
    this.profileApi.changePassword(currentPassword, newPassword).subscribe({
      next: () => {
        // The server has ended every session of this user, this one included.
        this.auth.clearSession();
        void this.router.navigate(['/login'], { queryParams: { reason: 'password-changed' } });
      },
      error: (error: unknown) => {
        this.savingPassword.set(false);
        const apiError = toApiException(error);
        if (!applyServerErrors(this.passwordForm, apiError)) {
          this.passwordError.set(apiError.message);
        }
      },
    });
  }
}
