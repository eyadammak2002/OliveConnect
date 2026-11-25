import { Component, inject } from '@angular/core';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-cooperative-workspace-page',
  templateUrl: './cooperative-workspace-page.html',
  styleUrl: './cooperative-workspace-page.css',
})
export class CooperativeWorkspacePage {
  readonly currentUser = inject(AuthService).currentUser;

  roleLabel(): string {
    const role = this.currentUser()?.role;
    return {
      ADMIN: 'Administrateur',
      FARMER: 'Agriculteur',
      COLLECTION_MANAGER: 'Responsable de collecte',
      TEAM_LEADER: 'Chef d’équipe de récolte',
      LOGISTICS_MANAGER: 'Responsable logistique',
      MILL_MANAGER: 'Responsable du pressoir',
    }[role ?? 'COLLECTION_MANAGER'];
  }
}
