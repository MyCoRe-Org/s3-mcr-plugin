<?xml version="1.0" encoding="UTF-8"?>
<!--
  ~ This file is part of ***  M y C o R e  ***
  ~ See http://www.mycore.de/ for details.
  ~
  ~ MyCoRe is free software: you can redistribute it and/or modify
  ~ it under the terms of the GNU General Public License as published by
  ~ the Free Software Foundation, either version 3 of the License, or
  ~ (at your option) any later version.
  ~
  ~ MyCoRe is distributed in the hope that it will be useful,
  ~ but WITHOUT ANY WARRANTY; without even the implied warranty of
  ~ MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
  ~ GNU General Public License for more details.
  ~
  ~ You should have received a copy of the GNU General Public License
  ~ along with MyCoRe.  If not, see <http://www.gnu.org/licenses/>.
  -->

<xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform" xmlns:mcr="xalan://org.mycore.common.xml.MCRXMLFunctions"
                xmlns:i18n="xalan://org.mycore.services.i18n.MCRTranslation" xmlns:mods="http://www.loc.gov/mods/v3" xmlns:xlink="http://www.w3.org/1999/xlink"
                xmlns:acl="xalan://org.mycore.access.MCRAccessManager"
                xmlns:embargo="xalan://org.mycore.mods.MCRMODSEmbargoUtils"
                xmlns:escape="xalan://org.apache.commons.text.StringEscapeUtils"
                xmlns:store="xalan://org.mycore.externalstore.util.MCRExternalStoreXMLFunctions"
                exclude-result-prefixes="i18n mcr mods xlink acl embargo escape store">
    <xsl:import href="xslImport:modsmeta:metadata/extended-file-browser.xsl" />
    <xsl:param name="CurrentLang" />
    <xsl:template match="/">
        <xsl:variable xmlns:encoder="xalan://java.net.URLEncoder" name="login-url"
          select="concat( $ServletsBaseURL, 'MCRLoginServlet?url=', encoder:encode( string( $RequestURL ) ) )" />
        <xsl:variable name="store-derivates"
          select="mycoreobject/structure/derobjects/derobject[classification[@classid='derivate_types'][@categid='external_store' or starts-with(@categid,'external_store_')]]" />
        <xsl:variable name="readable-store-derivates" select="$store-derivates[key('rights', @xlink:href)/@read]" />
        <xsl:variable name="can-manage" select="acl:checkPermission('manage-external-stores')" />
        <xsl:variable name="can-create"
          select="$can-manage and acl:checkPermission(mycoreobject/@ID, 'writedb') and (acl:checkPermission('create-derivate') or acl:checkPermission(concat('create-', substring-before(mycoreobject/@ID, '_'), '_derivate')))" />

        <xsl:choose>
            <xsl:when test="key('rights', mycoreobject/@ID)/@read">
                <div id="mir-extended-file-browser">
                    <xsl:choose>
                        <xsl:when test="$store-derivates and not($readable-store-derivates)">
                            <div id="mir-access-restricted">
                                <div class="alert alert-warning" role="alert">
                                    <xsl:variable name="embargo-date" select="embargo:getEmbargo(mycoreobject/@ID)" />
                                    <xsl:choose>
                                        <xsl:when test="string-length($embargo-date)&gt;0">
                                            <!-- embargo is active -->
                                            <xsl:value-of select="i18n:translate('component.mods.metaData.dictionary.accessCondition.embargo.available',$embargo-date)" />
                                        </xsl:when>
                                        <xsl:when test="mycoreobject/metadata/def.modsContainer/modsContainer/mods:mods/mods:accessCondition[@type='restriction on access'][substring-after(@xlink:href,'#')='intern']">
                                            <xsl:value-of disable-output-escaping="yes" select="i18n:translate('mir.derivate.no_access.intern',$login-url)" />
                                        </xsl:when>
                                        <xsl:when test="mycoreobject/metadata/def.modsContainer/modsContainer/mods:mods/mods:accessCondition[@type='restriction on access'][substring-after(@xlink:href,'#')='ipAddressRange']">
                                            <xsl:value-of select="i18n:translate('mir.derivate.no_access.ipAddressRange')" />
                                        </xsl:when>
                                        <xsl:otherwise>
                                            <xsl:value-of select="i18n:translate('mir.derivate.no_access')" />
                                        </xsl:otherwise>
                                    </xsl:choose>
                                </div>
                            </div>
                        </xsl:when>
                        <xsl:when test="$readable-store-derivates or $can-create">
                            <div class="mir_extended_file_browser">
                                <script src="{$WebApplicationBaseURL}webjars/vue/2.6.14/vue.min.js" />
                                <script src="{$WebApplicationBaseURL}vue/file-browser/fileBrowser.umd.min.js" />
                                <link href="{$WebApplicationBaseURL}vue/file-browser/fileBrowser.css" rel="stylesheet"/>
                                <div id="mir-extended-file-browser-mount">
                                    <fb base-url="{$WebApplicationBaseURL}" object-id="{mycoreobject/@ID}">
                                        <xsl:attribute name="stores">
                                            <xsl:apply-templates select="$readable-store-derivates" mode="store-json">
                                                <xsl:with-param name="can-manage" select="$can-manage" />
                                            </xsl:apply-templates>
                                        </xsl:attribute>
                                        <xsl:if test="$can-create">
                                            <xsl:attribute name="can-create" />
                                        </xsl:if>
                                    </fb>
                                </div>
                                <script>
                                    new Vue({
                                    components: {
                                    fb: fileBrowser
                                    }
                                    }).$mount('#mir-extended-file-browser-mount');
                                </script>
                            </div>
                        </xsl:when>
                    </xsl:choose>
                </div>
            </xsl:when>
            <xsl:otherwise>
                <xsl:comment>
                    <xsl:value-of select="'mir-extended-file-browser: no &quot;read&quot; permission'" />
                </xsl:comment>
            </xsl:otherwise>
        </xsl:choose>
        <xsl:apply-imports />
    </xsl:template>

    <xsl:template match="derobject" mode="store-json">
        <xsl:param name="can-manage" />
        <xsl:variable name="id" select="@xlink:href" />
        <xsl:variable name="title">
            <xsl:choose>
                <xsl:when test="title[@xml:lang=$CurrentLang]">
                    <xsl:value-of select="title[@xml:lang=$CurrentLang]" />
                </xsl:when>
                <xsl:when test="title">
                    <xsl:value-of select="title[1]" />
                </xsl:when>
                <xsl:otherwise>
                    <xsl:value-of select="$id" />
                </xsl:otherwise>
            </xsl:choose>
        </xsl:variable>
        <xsl:if test="position() = 1">[</xsl:if>
        <xsl:value-of select="concat('{&quot;id&quot;:&quot;', $id, '&quot;,&quot;title&quot;:&quot;', escape:escapeJson(string($title)), '&quot;')" />
        <xsl:value-of select="concat(',&quot;canEdit&quot;:', acl:checkPermission($id, 'writedb'))" />
        <xsl:value-of select="concat(',&quot;canManage&quot;:', $can-manage and acl:checkPermission($id, 'writedb'))" />
        <xsl:value-of select="concat(',&quot;canDelete&quot;:', acl:checkPermission($id, 'deletedb'))" />
        <xsl:value-of select="concat(',&quot;guestReadable&quot;:', store:isGuestReadable($id), '}')" />
        <xsl:choose>
            <xsl:when test="position() = last()">]</xsl:when>
            <xsl:otherwise>,</xsl:otherwise>
        </xsl:choose>
    </xsl:template>

</xsl:stylesheet>
