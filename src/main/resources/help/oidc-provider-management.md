<!--
Copyright (C) 2025-2026 Abdalla Bushnaq
Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
-->

**Identity Providers** lets administrators configure trusted OIDC sign-in
providers. This controls authentication, not product access or application roles.

Open a chapter for the task you need. **Expand all** opens every chapter;
**Collapse all** returns to the overview.

## Add a login provider

![Add a provider](images/help/light/OidcProviderManagementView/identity-provider-add-button.png)

Choose **Provider** and fill in the dialog. Its help explains the fields. Kassandra
checks the address before it saves the provider.

## Disable or delete a provider

![Login providers](images/help/light/OidcProviderManagementView/identity-providers-grid.png)

![Menu of a provider](images/help/light/OidcProviderManagementView/identity-provider-menu-.png)

The menu with the three dots at the end of a row has two entries:

- **Disable** removes the provider from the sign-in page, but keeps its data. **Enable**
  brings it back.
- **Delete** removes it completely, after a question.

People who use this provider can then not sign in any more. Check first that you still
have another way to sign in as an administrator. The undo history does not contain
these changes.

## Use the main menu and header

{{include:main-menu}}

{{include-admin:main-menu-admin}}

![Identity Providers help](images/help/light/OidcProviderManagementView/identity-provider-help-button.png)

The heading's question mark opens this help. Access remains administrator-only.
