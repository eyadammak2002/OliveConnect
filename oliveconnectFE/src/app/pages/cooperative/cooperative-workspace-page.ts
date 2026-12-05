import { TranslatePipe } from '../../i18n/i18n.pipes';
import { Component, inject } from '@angular/core';
import { AuthService } from '../../services/auth.service';
import { Role } from '../../models/user.model';
import { enumLabel } from '../../i18n/i18n.service';

@Component({
  imports: [TranslatePipe],
  selector: 'app-cooperative-workspace-page',
  templateUrl: './cooperative-workspace-page.html',
  styleUrl: './cooperative-workspace-page.css',
})
export class CooperativeWorkspacePage {
  readonly currentUser = inject(AuthService).currentUser;

  roleLabel(): string {
    const role = this.currentUser()?.role;
    return enumLabel('role', (role ?? 'COLLECTION_MANAGER') as Role);
  }
}
