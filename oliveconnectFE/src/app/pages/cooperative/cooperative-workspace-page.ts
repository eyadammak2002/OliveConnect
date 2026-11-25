import { Component, inject } from '@angular/core';
import { AuthService } from '../../services/auth.service';
import { Role } from '../../models/user.model';

@Component({
  selector: 'app-cooperative-workspace-page',
  templateUrl: './cooperative-workspace-page.html',
  styleUrl: './cooperative-workspace-page.css',
})
export class CooperativeWorkspacePage {
  readonly currentUser = inject(AuthService).currentUser;

  roleLabel(): string {
    const role = this.currentUser()?.role;
    const labels: Record<Role, string> = {
      ADMIN: 'Administrateur',
      FARMER: 'Agriculteur',
      COLLECTION_MANAGER: 'Responsable de collecte',
      TEAM_LEADER: 'Chef d’équipe',
      LOGISTICS_MANAGER: 'Responsable logistique',
      MILL_MANAGER: 'Responsable du pressoir',
    };
    return labels[role ?? 'COLLECTION_MANAGER'];
  }
}
