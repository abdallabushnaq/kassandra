<!--
Copyright (C) 2026 Abdalla Bushnaq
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

**Add login provider** connects Kassandra with a service that people use to sign in. The
service must support OpenID Connect.

![Name](images/help/light/OidcProviderDialog/identity-provider-name.png)

The name is shown on the sign-in page.

![Issuer URI](images/help/light/OidcProviderDialog/identity-provider-issuer.png)

The address of the service, as given in its OpenID Connect settings. It is not the
address of its sign-in page.

![Client ID](images/help/light/OidcProviderDialog/identity-provider-client-id.png)

![Client secret](images/help/light/OidcProviderDialog/identity-provider-client-secret.png)

Both come from the service, after you have registered Kassandra there. The secret is stored
encrypted and never shown again.

![Scopes](images/help/light/OidcProviderDialog/identity-provider-scopes.png)

The data that Kassandra asks for, separated by commas. The default is right for most services.

![Add](images/help/light/OidcProviderDialog/identity-provider-save-button.png)

**Add** checks the address and saves the provider. If something is wrong, the dialog stays
open and shows the reason.
